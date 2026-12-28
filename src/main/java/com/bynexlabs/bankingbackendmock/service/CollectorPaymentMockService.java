package com.bynexlabs.bankingbackendmock.service;

import com.bynexlabs.bankingbackendmock.DTO.CreationResult;
import com.bynexlabs.bankingbackendmock.DTO.collector.CollectorDaySummary;
import com.bynexlabs.bankingbackendmock.DTO.collector.CollectorMemberAccount;
import com.bynexlabs.bankingbackendmock.DTO.collector.CollectorMemberResponse;
import com.bynexlabs.bankingbackendmock.DTO.collector.CollectorPaymentRequest;
import com.bynexlabs.bankingbackendmock.DTO.collector.CollectorPaymentResponse;
import com.bynexlabs.bankingbackendmock.constant.AccountStatus;
import com.bynexlabs.bankingbackendmock.constant.AccountType;
import com.bynexlabs.bankingbackendmock.constant.CollectorPaymentType;
import com.bynexlabs.bankingbackendmock.constant.ErrorCode;
import com.bynexlabs.bankingbackendmock.constant.MembershipStatus;
import com.bynexlabs.bankingbackendmock.constant.TransactionChannel;
import com.bynexlabs.bankingbackendmock.constant.TransactionStatus;
import com.bynexlabs.bankingbackendmock.constant.TransactionType;
import com.bynexlabs.bankingbackendmock.exception.BadRequestException;
import com.bynexlabs.bankingbackendmock.exception.ConflictException;
import com.bynexlabs.bankingbackendmock.exception.ForbiddenException;
import com.bynexlabs.bankingbackendmock.exception.ResourceNotFoundException;
import com.bynexlabs.bankingbackendmock.store.AccountRecord;
import com.bynexlabs.bankingbackendmock.store.MemberRecord;
import com.bynexlabs.bankingbackendmock.store.MockDataStore;
import com.bynexlabs.bankingbackendmock.store.StaffRecord;
import com.bynexlabs.bankingbackendmock.store.TransactionRecord;
import com.bynexlabs.bankingbackendmock.util.RequestChecks;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * Payments collectors take in the field, with bankingbackend's checks in its order: savings
 * deposits and share purchases for members of the collector's branch, only after the member's
 * office first deposit, final on arrival with the phone's createdAt and updatedAt.
 */
@Service
@RequiredArgsConstructor
public class CollectorPaymentMockService {

    private static final Set<AccountType> COLLECTOR_ACCOUNT_TYPES = EnumSet.of(AccountType.SAVINGS, AccountType.SHARES);
    private static final Duration DEVICE_CLOCK_TOLERANCE = Duration.ofMinutes(5);
    private static final String KEY_REUSED = "This idempotency key was already used for a different transaction";

    private final MockDataStore store;
    private final ResponseMapper mapper;
    private final CollectorSubmissionMockService submissionService;
    private final CollectorLocationMockService locationService;
    private final Clock clock;

    /** Active members of the collector's branch with their active savings and shares accounts. */
    public List<CollectorMemberResponse> members(StaffRecord collector) {
        return store.locked(() -> {
            Map<UUID, List<CollectorMemberAccount>> accounts = new LinkedHashMap<>();
            for (AccountRecord account : store.getAccounts().values()) {
                MemberRecord member = store.memberOf(account);
                boolean usable = member.getBranchId().equals(collector.getBranchId())
                        && member.getStatus() == MembershipStatus.ACTIVE
                        && account.getStatus() == AccountStatus.ACTIVE
                        && COLLECTOR_ACCOUNT_TYPES.contains(account.getType());
                if (usable) {
                    accounts.computeIfAbsent(member.getId(), id -> new ArrayList<>())
                            .add(new CollectorMemberAccount(account.getAccountNumber(), account.getType()));
                }
            }
            return accounts.entrySet().stream()
                    .map(entry -> new CollectorMemberResponse(store.getMembers().get(entry.getKey()).fullName(),
                            entry.getValue()))
                    .toList();
        });
    }

    public CreationResult<CollectorPaymentResponse> record(CollectorPaymentRequest request, StaffRecord collector) {
        BigDecimal amount = RequestChecks.requireValidAmount(request.getAmount());
        String key = RequestChecks.requireValidKey(request.getIdempotencyKey());
        LocalDateTime now = LocalDateTime.now(clock);
        requireValidPhoneTimes(request.getCreatedAt(), request.getUpdatedAt(), now);
        return store.locked(() -> {
            Optional<TransactionRecord> existing = store.findTransactionByKey(key);
            if (existing.isPresent()) {
                // A retry or an offline re-sync gets the saved payment back, unchanged.
                TransactionRecord payment = existing.get();
                requireOwnSamePayment(payment, request, amount, collector);
                return CreationResult.repeated(mapper.collectorPayment(payment));
            }
            submissionService.requireCanRecord(collector);
            submissionService.requireCreatedAfterLastSubmission(collector, request.getCreatedAt());
            locationService.requireRecentLocation(collector, request.getCreatedAt());
            AccountRecord account = findAccount(request.getAccountNumber());
            requireAccountForType(account, request.getType());
            MemberRecord member = store.memberOf(account);
            if (!member.getBranchId().equals(collector.getBranchId())) {
                throw new ForbiddenException(ErrorCode.MEMBER_NOT_IN_YOUR_BRANCH, "This member isn't in your branch");
            }
            if (account.getStatus() != AccountStatus.ACTIVE || member.getStatus() != MembershipStatus.ACTIVE) {
                throw new ConflictException(ErrorCode.ACCOUNT_NOT_ACTIVE, "Account " + account.getAccountNumber() + " is not active");
            }
            if (!store.hasMadeFirstDeposit(member.getId())) {
                throw new ConflictException(ErrorCode.FIRST_DEPOSIT_AT_OFFICE, "This member's first deposit must be made at the office");
            }
            TransactionRecord payment = newPayment(request, key, amount, account, collector, now);
            // Final on arrival: the balance moves now (bankingbackend also posts the ledger and texts the member).
            account.credit(amount);
            store.getTransactions().add(payment);
            return CreationResult.created(mapper.collectorPayment(payment));
        });
    }

    /** GET /api/v1/collectors/me/payments/{transactionId}: the collector's own payments only. */
    public CollectorPaymentResponse get(UUID transactionId, StaffRecord collector) {
        return store.locked(() -> store.getTransactions().stream()
                .filter(transaction -> transaction.getId().equals(transactionId))
                .filter(transaction -> isOwnPayment(transaction, collector))
                .findFirst()
                .map(mapper::collectorPayment)
                .orElseThrow(() -> new ResourceNotFoundException(ErrorCode.TRANSACTION_NOT_FOUND, "Payment not found")));
    }

    /** The collector's own payments on a day (default today), newest first; totals leave out FAILED ones. */
    public CollectorDaySummary daySummary(StaffRecord collector, LocalDate date) {
        LocalDate day = date == null ? LocalDate.now(clock) : date;
        return store.locked(() -> {
            List<CollectorPaymentResponse> payments = store.getTransactions().stream()
                    .filter(transaction -> transaction.getChannel() == TransactionChannel.COLLECTOR
                            && collector.getStaffId().equals(transaction.getInitiatedByStaffId())
                            && transaction.getCreatedAt().toLocalDate().equals(day))
                    .sorted(Comparator.comparing(TransactionRecord::getCreatedAt).reversed())
                    .map(mapper::collectorPayment)
                    .toList();
            BigDecimal savings = BigDecimal.ZERO;
            BigDecimal shares = BigDecimal.ZERO;
            for (CollectorPaymentResponse payment : payments) {
                if (payment.status() == TransactionStatus.FAILED) {
                    continue;
                }
                if (payment.type() == CollectorPaymentType.SHARES) {
                    shares = shares.add(payment.amount());
                } else {
                    savings = savings.add(payment.amount());
                }
            }
            return new CollectorDaySummary(day, payments.size(), savings, shares, savings.add(shares), payments);
        });
    }

    private AccountRecord findAccount(String accountNumber) {
        if (accountNumber == null || accountNumber.isBlank()) {
            throw new BadRequestException(ErrorCode.ACCOUNT_NUMBER_REQUIRED, "Account number is required");
        }
        return store.findAccount(accountNumber).orElseThrow(() -> new ResourceNotFoundException(ErrorCode.ACCOUNT_NOT_FOUND, "Account not found"));
    }

    private static void requireAccountForType(AccountRecord account, CollectorPaymentType type) {
        AccountType expected = type == CollectorPaymentType.SHARES ? AccountType.SHARES : AccountType.SAVINGS;
        if (account.getType() != expected) {
            throw new BadRequestException(ErrorCode.WRONG_ACCOUNT_FOR_PAYMENT_TYPE, type == CollectorPaymentType.SHARES
                    ? "Share purchases go to the member's shares account"
                    : "Savings deposits go to the member's savings account");
        }
    }

    private static void requireOwnSamePayment(TransactionRecord payment, CollectorPaymentRequest request,
                                              BigDecimal amount, StaffRecord collector) {
        boolean own = isOwnPayment(payment, collector);
        String accountNumber = request.getAccountNumber() == null ? null : request.getAccountNumber().trim();
        boolean same = payment.getType() == typeFor(request.getType())
                && payment.getAmount().compareTo(amount) == 0
                && payment.getAccountNumber().equals(accountNumber);
        if (!own || !same) {
            throw new ConflictException(ErrorCode.IDEMPOTENCY_KEY_REUSED, KEY_REUSED);
        }
    }

    private static boolean isOwnPayment(TransactionRecord transaction, StaffRecord collector) {
        return transaction.getChannel() == TransactionChannel.COLLECTOR
                && collector.getStaffId().equals(transaction.getInitiatedByStaffId());
    }

    private static TransactionRecord newPayment(CollectorPaymentRequest request, String key, BigDecimal amount,
                                                AccountRecord account, StaffRecord collector, LocalDateTime now) {
        String description = request.getDescription() == null || request.getDescription().isBlank()
                ? null : request.getDescription().trim();
        return TransactionRecord.builder()
                .id(UUID.randomUUID())
                .idempotencyKey(key)
                .type(typeFor(request.getType()))
                .amount(amount)
                .accountNumber(account.getAccountNumber())
                .status(TransactionStatus.COMPLETED)
                .description(description)
                .initiatedByStaffId(collector.getStaffId())
                .channel(TransactionChannel.COLLECTOR)
                .createdAt(request.getCreatedAt())
                .updatedAt(request.getUpdatedAt())
                .receivedAt(now)
                .postedAt(now)
                .build();
    }

    private static TransactionType typeFor(CollectorPaymentType type) {
        return type == CollectorPaymentType.SHARES ? TransactionType.SHARES : TransactionType.DEPOSIT;
    }

    private static void requireValidPhoneTimes(LocalDateTime createdAt, LocalDateTime updatedAt, LocalDateTime now) {
        if (createdAt == null || updatedAt == null) {
            throw new BadRequestException(ErrorCode.PAYMENT_TIMES_REQUIRED, "createdAt and updatedAt are required");
        }
        LocalDateTime latest = now.plus(DEVICE_CLOCK_TOLERANCE);
        if (createdAt.isAfter(latest) || updatedAt.isAfter(latest)) {
            throw new BadRequestException(ErrorCode.PAYMENT_TIMES_IN_FUTURE, "createdAt and updatedAt can't be in the future. Check the phone's date and time");
        }
        if (updatedAt.isBefore(createdAt)) {
            throw new BadRequestException(ErrorCode.PAYMENT_UPDATED_BEFORE_CREATED, "updatedAt can't be before createdAt");
        }
    }
}
