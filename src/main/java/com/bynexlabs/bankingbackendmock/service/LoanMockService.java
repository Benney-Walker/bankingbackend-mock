package com.bynexlabs.bankingbackendmock.service;

import com.bynexlabs.bankingbackendmock.DTO.CreationResult;
import com.bynexlabs.bankingbackendmock.DTO.common.PageResponse;
import com.bynexlabs.bankingbackendmock.DTO.loan.LoanApplicationRequest;
import com.bynexlabs.bankingbackendmock.DTO.loan.LoanApplicationResponse;
import com.bynexlabs.bankingbackendmock.DTO.loan.LoanProductRequest;
import com.bynexlabs.bankingbackendmock.DTO.loan.LoanProductResponse;
import com.bynexlabs.bankingbackendmock.DTO.loan.LoanResponse;
import com.bynexlabs.bankingbackendmock.constant.AccountStatus;
import com.bynexlabs.bankingbackendmock.constant.AccountType;
import com.bynexlabs.bankingbackendmock.constant.ApplicationStatus;
import com.bynexlabs.bankingbackendmock.constant.AuditAction;
import com.bynexlabs.bankingbackendmock.constant.AuditTargetType;
import com.bynexlabs.bankingbackendmock.constant.ErrorCode;
import com.bynexlabs.bankingbackendmock.constant.FeeType;
import com.bynexlabs.bankingbackendmock.constant.LoanAccountStatus;
import com.bynexlabs.bankingbackendmock.constant.MembershipStatus;
import com.bynexlabs.bankingbackendmock.constant.TransactionChannel;
import com.bynexlabs.bankingbackendmock.constant.TransactionStatus;
import com.bynexlabs.bankingbackendmock.constant.TransactionType;
import com.bynexlabs.bankingbackendmock.exception.BadRequestException;
import com.bynexlabs.bankingbackendmock.exception.ConflictException;
import com.bynexlabs.bankingbackendmock.exception.ResourceNotFoundException;
import com.bynexlabs.bankingbackendmock.store.AccountRecord;
import com.bynexlabs.bankingbackendmock.store.InstallmentRecord;
import com.bynexlabs.bankingbackendmock.store.LoanApplicationRecord;
import com.bynexlabs.bankingbackendmock.store.LoanProductRecord;
import com.bynexlabs.bankingbackendmock.store.LoanRecord;
import com.bynexlabs.bankingbackendmock.store.MemberRecord;
import com.bynexlabs.bankingbackendmock.store.MockDataStore;
import com.bynexlabs.bankingbackendmock.store.StaffRecord;
import com.bynexlabs.bankingbackendmock.store.TransactionRecord;
import com.bynexlabs.bankingbackendmock.util.LoanMath;
import com.bynexlabs.bankingbackendmock.util.Money;
import com.bynexlabs.bankingbackendmock.util.Paging;
import com.bynexlabs.bankingbackendmock.util.RequestChecks;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * Loans with the owner's lending decisions (D25, D26) as bankingbackend applies them: flat yearly
 * interest, monthly installments on the payout day, approval pays the loan into the member's
 * savings or current account at once minus the processing fee. The mock has no daily repayment
 * job, so installments change only in the seed.
 */
@Service
@RequiredArgsConstructor
public class LoanMockService {

    private static final BigDecimal HUNDRED = new BigDecimal("100");
    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("d MMM yyyy", Locale.ENGLISH);

    private final MockDataStore store;
    private final ResponseMapper mapper;
    private final AuditMockService auditService;
    private final Clock clock;

    /** Managers see every product; agents only those on offer. By name. */
    public List<LoanProductResponse> products(boolean includeInactive) {
        return store.locked(() -> store.getLoanProducts().values().stream()
                .filter(product -> includeInactive || product.isActive())
                .sorted(Comparator.comparing(LoanProductRecord::getName))
                .map(mapper::loanProduct)
                .toList());
    }

    /** GET /api/v1/loan-products/{productId}: agents get 404 for a product that isn't on offer. */
    public LoanProductResponse product(Integer productId, boolean includeInactive) {
        return store.locked(() -> Optional.ofNullable(store.getLoanProducts().get(productId))
                .filter(product -> includeInactive || product.isActive())
                .map(mapper::loanProduct)
                .orElseThrow(() -> new ResourceNotFoundException(ErrorCode.LOAN_PRODUCT_NOT_FOUND,
                        "Loan product not found")));
    }

    public LoanProductResponse createProduct(LoanProductRequest request, String adminStaffId) {
        validateProduct(request);
        return store.locked(() -> {
            String name = request.getName().trim();
            requireProductNameFree(name, null);
            LoanProductRecord product = LoanProductRecord.builder().id(store.nextLoanProductId()).build();
            applyProduct(product, request, adminStaffId);
            store.getLoanProducts().put(product.getId(), product);
            auditService.record(adminStaffId, AuditAction.LOAN_PRODUCT_CREATED, AuditTargetType.LOAN_PRODUCT,
                    product.getId(), name);
            return mapper.loanProduct(product);
        });
    }

    public LoanProductResponse updateProduct(Integer productId, LoanProductRequest request, String adminStaffId) {
        validateProduct(request);
        return store.locked(() -> {
            LoanProductRecord product = findProduct(productId);
            requireProductNameFree(request.getName().trim(), productId);
            applyProduct(product, request, adminStaffId);
            auditService.record(adminStaffId, AuditAction.LOAN_PRODUCT_UPDATED, AuditTargetType.LOAN_PRODUCT,
                    productId, product.getName());
            return mapper.loanProduct(product);
        });
    }

    /**
     * 201 for a new application; a resend of the optional idempotency key answers the first one
     * (200), checked before the eligibility rules, as in bankingbackend.
     */
    public CreationResult<LoanApplicationResponse> apply(LoanApplicationRequest request, StaffRecord staff) {
        BigDecimal amount = RequestChecks.requireValidAmount(request.getAmount());
        String idempotencyKey = RequestChecks.optionalKey(request.getIdempotencyKey());
        return store.locked(() -> {
            Optional<LoanApplicationRecord> earlier = appliedWith(idempotencyKey);
            if (earlier.isPresent()) {
                return CreationResult.repeated(replayedApplication(earlier.get(), request, amount));
            }
            return CreationResult.created(newApplication(request, amount, idempotencyKey, staff));
        });
    }

    private LoanApplicationResponse newApplication(LoanApplicationRequest request, BigDecimal amount,
                                                   String idempotencyKey, StaffRecord staff) {
        LoanProductRecord product = findProduct(request.getProductId());
        requireOffered(product);
        requireWithinProduct(product, amount, request.getTermMonths());
        MemberRecord member = store.findMember(request.getMemberId())
                .orElseThrow(() -> new ResourceNotFoundException(ErrorCode.MEMBER_NOT_FOUND, "Member not found"));
        requireEligible(member);
        repaymentAccount(member);
        boolean waiting = store.getLoanApplications().values().stream()
                .anyMatch(application -> application.getMemberId().equals(member.getId())
                        && application.getStatus() == ApplicationStatus.PENDING);
        if (waiting) {
            throw new ConflictException(ErrorCode.LOAN_APPLICATION_PENDING, "This member already has a loan application waiting for review");
        }
        List<UUID> guarantors = requireGuarantors(request.getGuarantorMemberIds(), member, product);
        LoanApplicationRecord application = LoanApplicationRecord.builder()
                .id(UUID.randomUUID())
                .memberId(member.getId())
                .productId(product.getId())
                .requestedAmount(amount)
                .termMonths(request.getTermMonths())
                .purpose(request.getPurpose() == null || request.getPurpose().isBlank() ? null : request.getPurpose().trim())
                .status(ApplicationStatus.PENDING)
                .appliedByStaffId(staff.getStaffId())
                .idempotencyKey(idempotencyKey)
                .createdAt(LocalDateTime.now(clock))
                .guarantorMemberIds(new ArrayList<>(guarantors))
                .build();
        store.getLoanApplications().put(application.getId(), application);
        auditService.record(staff.getStaffId(), AuditAction.LOAN_APPLICATION_SUBMITTED,
                AuditTargetType.LOAN_APPLICATION, application.getId(), "GHS " + Money.ghs(amount) + " for "
                        + request.getTermMonths() + " months (" + product.getName() + ")");
        return mapper.loanApplication(application, true);
    }

    private Optional<LoanApplicationRecord> appliedWith(String idempotencyKey) {
        if (idempotencyKey == null) {
            return Optional.empty();
        }
        return store.getLoanApplications().values().stream()
                .filter(application -> idempotencyKey.equals(application.getIdempotencyKey()))
                .findFirst();
    }

    private LoanApplicationResponse replayedApplication(LoanApplicationRecord earlier, LoanApplicationRequest request,
                                                        BigDecimal amount) {
        boolean sameRequest = earlier.getMemberId().equals(request.getMemberId())
                && earlier.getProductId().equals(request.getProductId())
                && earlier.getRequestedAmount().compareTo(amount) == 0
                && earlier.getTermMonths().equals(request.getTermMonths());
        if (!sameRequest) {
            throw new ConflictException(ErrorCode.IDEMPOTENCY_KEY_REUSED,
                    "This idempotency key was already used for a different loan application");
        }
        return mapper.loanApplication(earlier, true);
    }

    /** Newest first, optionally by status and member. */
    public PageResponse<LoanApplicationResponse> applications(ApplicationStatus status, UUID memberId, int page, int size) {
        RequestChecks.requireValidPage(page, size);
        return store.locked(() -> Paging.page(store.getLoanApplications().values().stream()
                .filter(application -> status == null || application.getStatus() == status)
                .filter(application -> memberId == null || application.getMemberId().equals(memberId))
                .sorted(Comparator.comparing(LoanApplicationRecord::getCreatedAt).reversed())
                .map(application -> mapper.loanApplication(application, false))
                .toList(), page, size));
    }

    public LoanApplicationResponse application(UUID applicationId) {
        return store.locked(() -> mapper.loanApplication(findApplication(applicationId), true));
    }

    public LoanApplicationResponse approve(UUID applicationId, BigDecimal approvedAmount, StaffRecord admin) {
        return store.locked(() -> {
            LoanApplicationRecord application = pendingApplication(applicationId);
            LoanProductRecord product = findProduct(application.getProductId());
            requireOffered(product);
            BigDecimal amount = approvedAmount == null
                    ? application.getRequestedAmount() : RequestChecks.requireValidAmount(approvedAmount);
            if (amount.compareTo(application.getRequestedAmount()) > 0) {
                throw new BadRequestException(ErrorCode.APPROVED_AMOUNT_ABOVE_REQUESTED, "The approved amount can't be more than the GHS "
                        + Money.ghs(application.getRequestedAmount()) + " asked for");
            }
            if (amount.compareTo(product.getMinAmount()) < 0) {
                throw new BadRequestException(ErrorCode.APPROVED_AMOUNT_BELOW_MINIMUM, "The approved amount can't be less than the product's minimum of GHS "
                        + Money.ghs(product.getMinAmount()));
            }
            MemberRecord member = store.getMembers().get(application.getMemberId());
            AccountRecord account = repaymentAccount(member);
            requireEligible(member);
            BigDecimal fee = LoanMath.processingFee(product.getProcessingFeeType(), product.getProcessingFeeValue(), amount);
            if (fee.compareTo(amount) >= 0) {
                throw new ConflictException(ErrorCode.PROCESSING_FEE_TAKES_WHOLE_LOAN, "The processing fee of GHS " + Money.ghs(fee)
                        + " would take the whole loan; approve a larger amount or change the product's fee");
            }
            LoanRecord loan = disburse(application, product, member, account, amount, fee, admin);
            application.setApprovedAmount(amount);
            application.setStatus(ApplicationStatus.APPROVED);
            application.setReviewedByStaffId(admin.getStaffId());
            application.setReviewedAt(LocalDateTime.now(clock));
            application.setLoanId(loan.getId());
            auditService.record(admin.getStaffId(), AuditAction.LOAN_APPROVED, AuditTargetType.LOAN_APPLICATION,
                    applicationId, "Approved GHS " + Money.ghs(amount) + "; fee GHS " + Money.ghs(fee)
                            + "; paid into account " + account.getAccountNumber());
            return mapper.loanApplication(application, true);
        });
    }

    public LoanApplicationResponse reject(UUID applicationId, String reason, StaffRecord admin) {
        if (reason == null || reason.isBlank()) {
            throw new BadRequestException(ErrorCode.REJECTION_REASON_REQUIRED, "A reason is required to reject an application");
        }
        return store.locked(() -> {
            LoanApplicationRecord application = pendingApplication(applicationId);
            application.setStatus(ApplicationStatus.REJECTED);
            application.setRejectionReason(reason.trim());
            application.setReviewedByStaffId(admin.getStaffId());
            application.setReviewedAt(LocalDateTime.now(clock));
            auditService.record(admin.getStaffId(), AuditAction.LOAN_REJECTED, AuditTargetType.LOAN_APPLICATION,
                    applicationId, "Reason: " + reason.trim());
            return mapper.loanApplication(application, true);
        });
    }

    /** A member's loans, newest first, without installments. */
    public List<LoanResponse> memberLoans(UUID memberId) {
        return store.locked(() -> store.getLoans().values().stream()
                .filter(loan -> loan.getMemberId().equals(memberId))
                .sorted(Comparator.comparing(LoanRecord::getCreatedAt).reversed())
                .map(loan -> mapper.loan(loan, false))
                .toList());
    }

    public LoanResponse loan(UUID loanId) {
        return store.locked(() -> {
            LoanRecord loan = store.getLoans().get(loanId);
            if (loan == null) {
                throw new ResourceNotFoundException(ErrorCode.LOAN_NOT_FOUND, "Loan not found");
            }
            return mapper.loan(loan, true);
        });
    }

    // Pays the loan in at once, minus the fee, and plans the monthly installments from today.
    private LoanRecord disburse(LoanApplicationRecord application, LoanProductRecord product, MemberRecord member,
                                AccountRecord account, BigDecimal amount, BigDecimal fee, StaffRecord admin) {
        LocalDateTime now = LocalDateTime.now(clock);
        LocalDate today = now.toLocalDate();
        int months = application.getTermMonths();
        BigDecimal yearlyRate = product.getInterestRatePercent().divide(HUNDRED);
        BigDecimal interest = LoanMath.totalInterest(amount, yearlyRate, months);
        account.credit(amount.subtract(fee));
        store.getTransactions().add(TransactionRecord.builder()
                .id(UUID.randomUUID())
                .idempotencyKey("loan-disbursement-" + application.getId())
                .type(TransactionType.LOAN_DISBURSEMENT)
                .amount(amount)
                .feeAmount(fee)
                .accountNumber(account.getAccountNumber())
                .status(TransactionStatus.COMPLETED)
                .description(product.getName() + " loan")
                .initiatedByStaffId(admin.getStaffId())
                .channel(TransactionChannel.OFFICE)
                .createdAt(now)
                .postedAt(now)
                .build());
        List<InstallmentRecord> installments = LoanMath.schedule(amount, interest, months, today);
        LoanRecord loan = LoanRecord.builder()
                .id(UUID.randomUUID())
                .applicationId(application.getId())
                .memberId(member.getId())
                .accountNumber(account.getAccountNumber())
                .productName(product.getName())
                .amount(amount)
                .interestRatePercent(product.getInterestRatePercent())
                .totalInterest(interest)
                .processingFee(fee)
                .termMonths(months)
                .disbursementDate(today)
                .maturityDate(installments.get(installments.size() - 1).getDueDate())
                .status(LoanAccountStatus.ACTIVE)
                .createdAt(now)
                .installments(new ArrayList<>(installments))
                .build();
        store.getLoans().put(loan.getId(), loan);
        return loan;
    }

    private void requireEligible(MemberRecord member) {
        if (member.getStatus() != MembershipStatus.ACTIVE) {
            throw new ConflictException(ErrorCode.MEMBER_NOT_ACTIVE, "Only active members (KYC done) can get a loan; this member is " + member.getStatus());
        }
        int months = store.getSettings().getLoanMinMembershipMonths();
        LocalDate joined = member.getCreatedAt().toLocalDate();
        LocalDate eligibleFrom = joined.plusMonths(months);
        if (eligibleFrom.isAfter(LocalDate.now(clock))) {
            throw new ConflictException(ErrorCode.MEMBERSHIP_TOO_SHORT, "A member needs " + months + " months of membership before a loan. This member joined on "
                    + joined.format(DAY) + " and can apply from " + eligibleFrom.format(DAY));
        }
        boolean repaying = store.getLoans().values().stream()
                .anyMatch(loan -> loan.getMemberId().equals(member.getId()) && loan.getStatus() == LoanAccountStatus.ACTIVE);
        if (repaying) {
            throw new ConflictException(ErrorCode.LOAN_ALREADY_ACTIVE, "This member already has a loan being repaid; one loan at a time");
        }
    }

    private AccountRecord repaymentAccount(MemberRecord member) {
        AccountRecord account = store.accountsOf(member.getId()).stream()
                .filter(candidate -> candidate.getType() != AccountType.SHARES)
                .findFirst()
                .orElseThrow(() -> new ConflictException(ErrorCode.NO_PAYOUT_ACCOUNT, "This member has no savings or current account to pay the loan into"));
        if (account.getStatus() != AccountStatus.ACTIVE) {
            throw new ConflictException(ErrorCode.ACCOUNT_NOT_ACTIVE, "The member's account " + account.getAccountNumber() + " is " + account.getStatus());
        }
        return account;
    }

    private List<UUID> requireGuarantors(List<UUID> ids, MemberRecord borrower, LoanProductRecord product) {
        List<UUID> requested = ids == null ? List.of() : ids;
        Set<UUID> distinct = new HashSet<>(requested);
        if (distinct.size() != requested.size()) {
            throw new BadRequestException(ErrorCode.GUARANTOR_LISTED_TWICE, "The same guarantor is listed twice");
        }
        if (distinct.size() != product.getGuarantorsRequired()) {
            throw new BadRequestException(ErrorCode.GUARANTOR_COUNT_WRONG, product.getName() + " needs " + product.getGuarantorsRequired()
                    + " guarantor(s); " + distinct.size() + " given");
        }
        if (distinct.contains(borrower.getId())) {
            throw new BadRequestException(ErrorCode.SELF_GUARANTEE, "A member can't guarantee their own loan");
        }
        for (UUID id : requested) {
            MemberRecord guarantor = store.findMember(id)
                    .orElseThrow(() -> new ResourceNotFoundException(ErrorCode.GUARANTOR_NOT_FOUND, "Guarantor not found"));
            if (guarantor.getStatus() != MembershipStatus.ACTIVE) {
                throw new ConflictException(ErrorCode.GUARANTOR_NOT_ACTIVE, "Guarantor " + guarantor.fullName() + " is not an active member");
            }
        }
        return requested;
    }

    private static void requireWithinProduct(LoanProductRecord product, BigDecimal amount, Integer termMonths) {
        if (amount.compareTo(product.getMinAmount()) < 0 || amount.compareTo(product.getMaxAmount()) > 0) {
            throw new BadRequestException(ErrorCode.LOAN_AMOUNT_OUT_OF_RANGE, "The amount must be between GHS " + Money.ghs(product.getMinAmount())
                    + " and GHS " + Money.ghs(product.getMaxAmount()) + " for " + product.getName());
        }
        if (termMonths == null || termMonths < 1 || termMonths > product.getMaxTermMonths()) {
            throw new BadRequestException(ErrorCode.LOAN_TERM_OUT_OF_RANGE, "The term must be between 1 and " + product.getMaxTermMonths() + " months for "
                    + product.getName());
        }
    }

    private static void requireOffered(LoanProductRecord product) {
        if (!product.isActive()) {
            throw new ConflictException(ErrorCode.LOAN_PRODUCT_NOT_OFFERED, "The loan product " + product.getName() + " is not offered at the moment");
        }
    }

    private LoanProductRecord findProduct(Integer productId) {
        LoanProductRecord product = productId == null ? null : store.getLoanProducts().get(productId);
        if (product == null) {
            throw new ResourceNotFoundException(ErrorCode.LOAN_PRODUCT_NOT_FOUND, "Loan product not found");
        }
        return product;
    }

    private LoanApplicationRecord findApplication(UUID applicationId) {
        LoanApplicationRecord application = store.getLoanApplications().get(applicationId);
        if (application == null) {
            throw new ResourceNotFoundException(ErrorCode.LOAN_APPLICATION_NOT_FOUND, "Loan application not found");
        }
        return application;
    }

    private LoanApplicationRecord pendingApplication(UUID applicationId) {
        LoanApplicationRecord application = findApplication(applicationId);
        if (application.getStatus() != ApplicationStatus.PENDING) {
            throw new ConflictException(ErrorCode.APPLICATION_ALREADY_REVIEWED, "This application was already "
                    + application.getStatus().name().toLowerCase(Locale.ENGLISH));
        }
        return application;
    }

    private void requireProductNameFree(String name, Integer ignoredProductId) {
        boolean taken = store.getLoanProducts().values().stream()
                .anyMatch(product -> !Objects.equals(product.getId(), ignoredProductId)
                        && product.getName().equalsIgnoreCase(name));
        if (taken) {
            throw new ConflictException(ErrorCode.LOAN_PRODUCT_NAME_TAKEN, "A loan product called " + name + " already exists");
        }
    }

    private void applyProduct(LoanProductRecord product, LoanProductRequest request, String adminStaffId) {
        product.setName(request.getName().trim());
        product.setInterestRatePercent(request.getInterestRatePercent());
        product.setMinAmount(request.getMinAmount());
        product.setMaxAmount(request.getMaxAmount());
        product.setMaxTermMonths(request.getMaxTermMonths());
        product.setProcessingFeeType(request.getProcessingFeeType());
        product.setProcessingFeeValue(request.getProcessingFeeValue());
        product.setGuarantorsRequired(request.getGuarantorsRequired());
        product.setActive(Boolean.TRUE.equals(request.getActive()));
        product.setUpdatedAt(LocalDateTime.now(clock));
        product.setUpdatedBy(adminStaffId);
    }

    private static void validateProduct(LoanProductRequest request) {
        if (request.getName() == null || request.getName().isBlank()) {
            throw new BadRequestException(ErrorCode.LOAN_PRODUCT_NAME_REQUIRED, "Name is required");
        }
        if (request.getMaxAmount().compareTo(request.getMinAmount()) < 0) {
            throw new BadRequestException(ErrorCode.MAX_AMOUNT_BELOW_MIN, "The maximum amount can't be less than the minimum amount");
        }
        if (request.getProcessingFeeType() == FeeType.PERCENTAGE
                && request.getProcessingFeeValue().compareTo(HUNDRED) >= 0) {
            throw new BadRequestException(ErrorCode.PROCESSING_FEE_PERCENT_TOO_HIGH, "A percentage processing fee must be below 100");
        }
        if (request.getProcessingFeeType() == FeeType.FLAT
                && request.getProcessingFeeValue().compareTo(request.getMinAmount()) >= 0) {
            throw new BadRequestException(ErrorCode.FLAT_FEE_TOO_HIGH, "A flat processing fee must be less than the minimum amount, or nothing would be paid out");
        }
    }
}
