package com.bynexlabs.bankingbackendmock.service;

import com.bynexlabs.bankingbackendmock.DTO.CreationResult;
import com.bynexlabs.bankingbackendmock.DTO.common.PageResponse;
import com.bynexlabs.bankingbackendmock.DTO.transaction.AccountBalanceResponse;
import com.bynexlabs.bankingbackendmock.DTO.transaction.TransactionRequest;
import com.bynexlabs.bankingbackendmock.DTO.transaction.TransactionResponse;
import com.bynexlabs.bankingbackendmock.DTO.transaction.TransferRequest;
import com.bynexlabs.bankingbackendmock.constant.AccountStatus;
import com.bynexlabs.bankingbackendmock.constant.AccountType;
import com.bynexlabs.bankingbackendmock.constant.ErrorCode;
import com.bynexlabs.bankingbackendmock.constant.FeeType;
import com.bynexlabs.bankingbackendmock.constant.MembershipStatus;
import com.bynexlabs.bankingbackendmock.constant.TransactionChannel;
import com.bynexlabs.bankingbackendmock.constant.TransactionStatus;
import com.bynexlabs.bankingbackendmock.constant.TransactionType;
import com.bynexlabs.bankingbackendmock.exception.BadRequestException;
import com.bynexlabs.bankingbackendmock.exception.ConflictException;
import com.bynexlabs.bankingbackendmock.exception.ResourceNotFoundException;
import com.bynexlabs.bankingbackendmock.store.AccountRecord;
import com.bynexlabs.bankingbackendmock.store.MemberRecord;
import com.bynexlabs.bankingbackendmock.store.MockDataStore;
import com.bynexlabs.bankingbackendmock.store.SettingsRecord;
import com.bynexlabs.bankingbackendmock.store.StaffRecord;
import com.bynexlabs.bankingbackendmock.store.TransactionRecord;
import com.bynexlabs.bankingbackendmock.util.Money;
import com.bynexlabs.bankingbackendmock.util.Paging;
import com.bynexlabs.bankingbackendmock.util.RequestChecks;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

/**
 * Office money movements (managers and agents) with bankingbackend's rules and messages:
 * the first deposit's fixed share part, share purchases after the first deposit, withdrawals with
 * the fee on top, minimum balance and daily limit, and transfers between savings and current
 * accounts. A key already used returns its first result; with a different request it's a 409.
 */
@Service
@RequiredArgsConstructor
public class MoneyMovementMockService {

    private static final BigDecimal HUNDRED = new BigDecimal("100");
    private static final int FEE_SCALE = 2;
    private static final String KEY_REUSED = "This idempotency key was already used for a different transaction";

    private final MockDataStore store;
    private final ResponseMapper mapper;
    private final Clock clock;

    public CreationResult<TransactionResponse> deposit(TransactionRequest request, StaffRecord staff) {
        BigDecimal amount = RequestChecks.requireValidAmount(request.getAmount());
        String key = RequestChecks.requireValidKey(request.getIdempotencyKey());
        return store.locked(() -> replay(key, TransactionType.DEPOSIT, request.getAccountNumber(), null, amount)
                .map(CreationResult::repeated)
                .orElseGet(() -> CreationResult.created(recordDeposit(key, amount, request, staff))));
    }

    public CreationResult<TransactionResponse> purchaseShares(TransactionRequest request, StaffRecord staff) {
        BigDecimal amount = RequestChecks.requireValidAmount(request.getAmount());
        String key = RequestChecks.requireValidKey(request.getIdempotencyKey());
        return store.locked(() -> replay(key, TransactionType.SHARES, request.getAccountNumber(), null, amount)
                .map(CreationResult::repeated)
                .orElseGet(() -> {
                    AccountRecord account = usableAccount(request.getAccountNumber());
                    requireSharesAccountExists(account.getMemberId());
                    if (account.getType() != AccountType.SHARES) {
                        throw new BadRequestException(ErrorCode.WRONG_ACCOUNT_FOR_PAYMENT_TYPE, "Share purchases go to the member's shares account");
                    }
                    requireFirstDepositMade(account, "This member's first transaction must be a deposit");
                    account.credit(amount);
                    return CreationResult.created(save(newTransaction(key, TransactionType.SHARES, amount, account, staff,
                            request.getDescription())));
                }));
    }

    public CreationResult<TransactionResponse> withdraw(TransactionRequest request, StaffRecord staff) {
        BigDecimal amount = RequestChecks.requireValidAmount(request.getAmount());
        String key = RequestChecks.requireValidKey(request.getIdempotencyKey());
        return store.locked(() -> replay(key, TransactionType.WITHDRAWAL, request.getAccountNumber(), null, amount)
                .map(CreationResult::repeated)
                .orElseGet(() -> CreationResult.created(recordWithdrawal(key, amount, request, staff))));
    }

    public CreationResult<TransactionResponse> transfer(TransferRequest request, StaffRecord staff) {
        BigDecimal amount = RequestChecks.requireValidAmount(request.getAmount());
        String key = RequestChecks.requireValidKey(request.getIdempotencyKey());
        return store.locked(() -> replay(key, TransactionType.TRANSFER, request.getFromAccountNumber(),
                request.getToAccountNumber(), amount)
                .map(CreationResult::repeated)
                .orElseGet(() -> CreationResult.created(recordTransfer(key, amount, request, staff))));
    }

    /** GET /api/v1/transactions/{transactionId}: any branch, for managers and agents. */
    public TransactionResponse getTransaction(UUID transactionId) {
        return store.locked(() -> store.getTransactions().stream()
                .filter(transaction -> transaction.getId().equals(transactionId))
                .findFirst()
                .map(mapper::transaction)
                .orElseThrow(() -> new ResourceNotFoundException(ErrorCode.TRANSACTION_NOT_FOUND, "Transaction not found")));
    }

    public AccountBalanceResponse getAccount(String accountNumber) {
        return store.locked(() -> mapper.accountBalance(findAccount(accountNumber)));
    }

    /** Transactions where the account is either side, newest first. */
    public PageResponse<TransactionResponse> history(String accountNumber, int page, int size) {
        RequestChecks.requireValidPage(page, size);
        return store.locked(() -> {
            AccountRecord account = findAccount(accountNumber);
            return Paging.page(store.getTransactions().stream()
                    .filter(transaction -> transaction.touches(account.getAccountNumber()))
                    .sorted(Comparator.comparing(TransactionRecord::getCreatedAt).reversed())
                    .map(mapper::transaction)
                    .toList(), page, size);
        });
    }

    private TransactionResponse recordDeposit(String key, BigDecimal amount, TransactionRequest request, StaffRecord staff) {
        AccountRecord account = usableAccount(request.getAccountNumber());
        AccountRecord sharesAccount = requireSharesAccountExists(account.getMemberId());
        requireSavingsOrCurrent(account,
                "Deposits go to a savings or current account; use a share purchase for the shares account");
        TransactionRecord transaction = newTransaction(key, TransactionType.DEPOSIT, amount, account, staff,
                request.getDescription());
        if (store.hasMadeFirstDeposit(account.getMemberId())) {
            account.credit(amount);
            return save(transaction);
        }
        SettingsRecord settings = store.getSettings();
        if (amount.compareTo(settings.getMinFirstDeposit()) < 0) {
            throw new BadRequestException(ErrorCode.FIRST_DEPOSIT_TOO_SMALL, "The first deposit must be at least GHS " + Money.ghs(settings.getMinFirstDeposit()));
        }
        // The first deposit is one entry: the fixed share amount goes to the shares account, the rest here.
        BigDecimal shares = settings.getInitialShareAmount();
        account.credit(amount.subtract(shares));
        transaction.setShareAmount(shares);
        if (shares.signum() > 0) {
            sharesAccount.credit(shares);
            transaction.setCounterpartyAccountNumber(sharesAccount.getAccountNumber());
        }
        return save(transaction);
    }

    private TransactionResponse recordWithdrawal(String key, BigDecimal amount, TransactionRequest request,
                                                 StaffRecord staff) {
        AccountRecord account = usableAccount(request.getAccountNumber());
        requireSavingsOrCurrent(account, "Withdrawals are only from savings or current accounts");
        SettingsRecord settings = store.getSettings();
        BigDecimal fee = withdrawalFee(settings, amount);
        BigDecimal left = account.getAvailableBalance().subtract(amount).subtract(fee);
        if (left.compareTo(settings.getWithdrawalMinBalance()) < 0) {
            throw new ConflictException(ErrorCode.INSUFFICIENT_BALANCE, "Insufficient balance: the account must keep at least GHS "
                    + Money.ghs(settings.getWithdrawalMinBalance()) + " after the withdrawal and its fee of GHS "
                    + Money.ghs(fee) + ". The most that can be withdrawn now is GHS "
                    + Money.ghs(maxWithdrawable(account, settings)));
        }
        BigDecimal withdrawnToday = withdrawnToday(account.getAccountNumber());
        if (withdrawnToday.add(amount).compareTo(settings.getWithdrawalDailyLimit()) > 0) {
            BigDecimal remaining = settings.getWithdrawalDailyLimit().subtract(withdrawnToday).max(BigDecimal.ZERO);
            throw new ConflictException(ErrorCode.DAILY_WITHDRAWAL_LIMIT_REACHED, "This would go over the daily withdrawal limit of GHS "
                    + Money.ghs(settings.getWithdrawalDailyLimit()) + ". GHS " + Money.ghs(remaining)
                    + " can still be withdrawn from this account today");
        }
        account.debit(amount.add(fee));
        TransactionRecord transaction = newTransaction(key, TransactionType.WITHDRAWAL, amount, account, staff,
                request.getDescription());
        transaction.setFeeAmount(fee);
        return save(transaction);
    }

    private TransactionResponse recordTransfer(String key, BigDecimal amount, TransferRequest request, StaffRecord staff) {
        if (Objects.equals(trimmed(request.getFromAccountNumber()), trimmed(request.getToAccountNumber()))) {
            throw new BadRequestException(ErrorCode.SAME_ACCOUNT_TRANSFER, "Cannot transfer to the same account");
        }
        AccountRecord from = usableAccount(request.getFromAccountNumber());
        AccountRecord to = usableAccount(request.getToAccountNumber());
        requireSavingsOrCurrent(from, "Transfers are only between savings and current accounts");
        requireSavingsOrCurrent(to, "Transfers are only between savings and current accounts");
        requireFirstDepositMade(to, "The receiving member's first transaction must be a deposit");
        SettingsRecord settings = store.getSettings();
        if (from.getAvailableBalance().subtract(amount).compareTo(settings.getWithdrawalMinBalance()) < 0) {
            BigDecimal max = from.getAvailableBalance().subtract(settings.getWithdrawalMinBalance()).max(BigDecimal.ZERO);
            throw new ConflictException(ErrorCode.INSUFFICIENT_BALANCE, "Insufficient balance: the source account must keep at least GHS "
                    + Money.ghs(settings.getWithdrawalMinBalance()) + ". The most that can be transferred now is GHS "
                    + Money.ghs(max));
        }
        from.debit(amount);
        to.credit(amount);
        TransactionRecord transaction = newTransaction(key, TransactionType.TRANSFER, amount, from, staff,
                request.getDescription());
        transaction.setCounterpartyAccountNumber(to.getAccountNumber());
        return save(transaction);
    }

    // A key already recorded answers first, before any account check, so a retry always gets its
    // original result; the same key for a different request is refused.
    private Optional<TransactionResponse> replay(String key, TransactionType type, String accountNumber,
                                                 String counterpartyAccountNumber, BigDecimal amount) {
        return store.findTransactionByKey(key).map(existing -> {
            boolean same = existing.getType() == type
                    && existing.getAmount().compareTo(amount) == 0
                    && Objects.equals(existing.getAccountNumber(), trimmed(accountNumber))
                    && (counterpartyAccountNumber == null
                    || Objects.equals(existing.getCounterpartyAccountNumber(), trimmed(counterpartyAccountNumber)));
            if (!same) {
                throw new ConflictException(ErrorCode.IDEMPOTENCY_KEY_REUSED, KEY_REUSED);
            }
            return mapper.transaction(existing);
        });
    }

    private TransactionResponse save(TransactionRecord transaction) {
        store.getTransactions().add(transaction);
        return mapper.transaction(transaction);
    }

    private TransactionRecord newTransaction(String key, TransactionType type, BigDecimal amount, AccountRecord account,
                                             StaffRecord staff, String description) {
        LocalDateTime now = LocalDateTime.now(clock);
        return TransactionRecord.builder()
                .id(UUID.randomUUID())
                .idempotencyKey(key)
                .type(type)
                .amount(amount)
                .accountNumber(account.getAccountNumber())
                .status(TransactionStatus.COMPLETED)
                .description(description == null || description.isBlank() ? null : description.trim())
                .initiatedByStaffId(staff.getStaffId())
                .channel(TransactionChannel.OFFICE)
                .createdAt(now)
                .postedAt(now)
                .build();
    }

    private AccountRecord findAccount(String accountNumber) {
        if (accountNumber == null || accountNumber.isBlank()) {
            throw new BadRequestException(ErrorCode.ACCOUNT_NUMBER_REQUIRED, "Account number is required");
        }
        return store.findAccount(accountNumber).orElseThrow(() -> new ResourceNotFoundException(ErrorCode.ACCOUNT_NOT_FOUND, "Account not found"));
    }

    // bankingbackend locks only accounts that can move money: active, with an active member.
    private AccountRecord usableAccount(String accountNumber) {
        AccountRecord account = findAccount(accountNumber);
        if (account.getStatus() != AccountStatus.ACTIVE) {
            throw new ConflictException(ErrorCode.ACCOUNT_NOT_ACTIVE, "Account " + account.getAccountNumber() + " is " + account.getStatus());
        }
        MemberRecord member = store.memberOf(account);
        if (member.getStatus() != MembershipStatus.ACTIVE) {
            throw new ConflictException(ErrorCode.ACCOUNT_OWNER_NOT_ACTIVE, "The member who owns account " + account.getAccountNumber() + " is not active");
        }
        return account;
    }

    private AccountRecord requireSharesAccountExists(UUID memberId) {
        return store.accountOfType(memberId, AccountType.SHARES)
                .orElseThrow(() -> new ConflictException(ErrorCode.SHARES_ACCOUNT_MISSING, "This member's shares account hasn't been created yet"));
    }

    private void requireFirstDepositMade(AccountRecord account, String message) {
        if (!store.hasMadeFirstDeposit(account.getMemberId())) {
            throw new ConflictException(ErrorCode.FIRST_DEPOSIT_REQUIRED, message);
        }
    }

    private BigDecimal withdrawnToday(String accountNumber) {
        LocalDate today = LocalDate.now(clock);
        return store.getTransactions().stream()
                .filter(transaction -> transaction.getType() == TransactionType.WITHDRAWAL && transaction.isCompleted()
                        && accountNumber.equals(transaction.getAccountNumber())
                        && transaction.getCreatedAt().toLocalDate().equals(today))
                .map(TransactionRecord::getAmount)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    private static void requireSavingsOrCurrent(AccountRecord account, String message) {
        if (account.getType() != AccountType.SAVINGS && account.getType() != AccountType.CURRENT) {
            throw new BadRequestException(ErrorCode.WRONG_ACCOUNT_FOR_PAYMENT_TYPE, message);
        }
    }

    private static BigDecimal withdrawalFee(SettingsRecord settings, BigDecimal amount) {
        if (!settings.isWithdrawalFeeEnabled()) {
            return BigDecimal.ZERO;
        }
        if (settings.getWithdrawalFeeType() == FeeType.PERCENTAGE) {
            return amount.multiply(settings.getWithdrawalFeeValue()).divide(HUNDRED, FEE_SCALE, RoundingMode.HALF_UP);
        }
        return settings.getWithdrawalFeeValue();
    }

    private static BigDecimal maxWithdrawable(AccountRecord account, SettingsRecord settings) {
        BigDecimal spendable = account.getAvailableBalance().subtract(settings.getWithdrawalMinBalance());
        if (spendable.signum() <= 0) {
            return BigDecimal.ZERO;
        }
        if (!settings.isWithdrawalFeeEnabled()) {
            return spendable;
        }
        BigDecimal max = settings.getWithdrawalFeeType() == FeeType.FLAT
                ? spendable.subtract(settings.getWithdrawalFeeValue())
                : spendable.multiply(HUNDRED).divide(HUNDRED.add(settings.getWithdrawalFeeValue()), FEE_SCALE,
                RoundingMode.DOWN);
        return max.max(BigDecimal.ZERO);
    }

    private static String trimmed(String value) {
        return value == null ? null : value.trim();
    }
}
