package com.bynexlabs.bankingbackendmock.service;

import com.bynexlabs.bankingbackendmock.DTO.audit.AuditLogEntryResponse;
import com.bynexlabs.bankingbackendmock.DTO.branch.BranchResponse;
import com.bynexlabs.bankingbackendmock.DTO.collector.CollectorPaymentResponse;
import com.bynexlabs.bankingbackendmock.DTO.collector.CollectorSubmissionResponse;
import com.bynexlabs.bankingbackendmock.DTO.loan.LoanApplicationResponse;
import com.bynexlabs.bankingbackendmock.DTO.loan.LoanGuarantorResponse;
import com.bynexlabs.bankingbackendmock.DTO.loan.LoanInstallmentResponse;
import com.bynexlabs.bankingbackendmock.DTO.loan.LoanProductResponse;
import com.bynexlabs.bankingbackendmock.DTO.loan.LoanResponse;
import com.bynexlabs.bankingbackendmock.DTO.member.KycRecordResponse;
import com.bynexlabs.bankingbackendmock.DTO.member.MemberAccountSummary;
import com.bynexlabs.bankingbackendmock.DTO.member.MemberProfileResponse;
import com.bynexlabs.bankingbackendmock.DTO.member.MemberSummaryResponse;
import com.bynexlabs.bankingbackendmock.DTO.member.MemberUpdateProposalResponse;
import com.bynexlabs.bankingbackendmock.DTO.member.MemberUpdateValues;
import com.bynexlabs.bankingbackendmock.DTO.staff.StaffResponse;
import com.bynexlabs.bankingbackendmock.DTO.transaction.AccountBalanceResponse;
import com.bynexlabs.bankingbackendmock.DTO.transaction.TransactionResponse;
import com.bynexlabs.bankingbackendmock.constant.CollectorPaymentType;
import com.bynexlabs.bankingbackendmock.constant.ScheduleStatus;
import com.bynexlabs.bankingbackendmock.constant.TransactionType;
import com.bynexlabs.bankingbackendmock.store.AccountRecord;
import com.bynexlabs.bankingbackendmock.store.AuditRecord;
import com.bynexlabs.bankingbackendmock.store.BranchRecord;
import com.bynexlabs.bankingbackendmock.store.InstallmentRecord;
import com.bynexlabs.bankingbackendmock.store.KycRecord;
import com.bynexlabs.bankingbackendmock.store.LoanApplicationRecord;
import com.bynexlabs.bankingbackendmock.store.LoanProductRecord;
import com.bynexlabs.bankingbackendmock.store.LoanRecord;
import com.bynexlabs.bankingbackendmock.store.MemberRecord;
import com.bynexlabs.bankingbackendmock.store.MemberUpdateProposalRecord;
import com.bynexlabs.bankingbackendmock.store.MockDataStore;
import com.bynexlabs.bankingbackendmock.store.StaffRecord;
import com.bynexlabs.bankingbackendmock.store.SubmissionRecord;
import com.bynexlabs.bankingbackendmock.store.TransactionRecord;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Turns in-memory records into the DTOs bankingbackend returns, field for field, so the JSON
 * matches. Call inside the store's lock: it reads related records (branch, member, staff).
 */
@Component
@RequiredArgsConstructor
public class ResponseMapper {

    private final MockDataStore store;

    public StaffResponse staff(StaffRecord staff) {
        return StaffResponse.builder()
                .staffId(staff.getStaffId())
                .firstName(staff.getFirstName())
                .middleName(staff.getMiddleName() == null || staff.getMiddleName().isBlank() ? null : staff.getMiddleName())
                .lastName(staff.getLastName())
                .dateOfBirth(staff.getDateOfBirth())
                .phoneNumber(staff.getPhoneNumber())
                .email(staff.getEmail())
                .residentialAddress(staff.getResidentialAddress())
                .branchId(staff.getBranchId())
                .deviceRegisteredAt(staff.getDeviceRegisteredAt())
                .branchName(store.branchName(staff.getBranchId()))
                .lockedAt(staff.getLockedAt())
                .status(staff.getStatus())
                .roles(List.copyOf(staff.getRoles()))
                .createdAt(staff.getCreatedAt())
                .updatedAt(staff.getUpdatedAt())
                .build();
    }

    public BranchResponse branch(BranchRecord branch) {
        return new BranchResponse(branch.getId(), branch.getName());
    }

    public List<MemberAccountSummary> accountSummaries(UUID memberId) {
        return store.accountsOf(memberId).stream()
                .map(account -> new MemberAccountSummary(account.getAccountNumber(), account.getType(), account.getStatus()))
                .toList();
    }

    public MemberProfileResponse memberProfile(MemberRecord member) {
        return MemberProfileResponse.builder()
                .memberId(member.getId())
                .firstName(member.getFirstName())
                .middleName(member.getMiddleName())
                .lastName(member.getLastName())
                .dateOfBirth(member.getDateOfBirth())
                .phoneNumber(member.getPhoneNumber())
                .residentialAddress(member.getResidentialAddress())
                .occupation(member.getOccupation())
                .membershipStatus(member.getStatus())
                .branchId(member.getBranchId())
                .branchName(store.branchName(member.getBranchId()))
                .registeredByStaffId(member.getRegisteredByStaffId())
                .createdAt(member.getCreatedAt())
                .updatedAt(member.getUpdatedAt())
                .accounts(accountSummaries(member.getId()))
                .build();
    }

    /**
     * What an agent sees of another branch's member (bankingbackend's limitedFrom): no date of
     * birth, address, occupation or registered-by, and limitedView true.
     */
    public MemberProfileResponse limitedMemberProfile(MemberRecord member) {
        MemberProfileResponse profile = memberProfile(member);
        profile.setDateOfBirth(null);
        profile.setResidentialAddress(null);
        profile.setOccupation(null);
        profile.setRegisteredByStaffId(null);
        profile.setLimitedView(true);
        return profile;
    }

    public MemberSummaryResponse memberSummary(MemberRecord member, boolean showPhone) {
        return MemberSummaryResponse.builder()
                .memberId(member.getId())
                .firstName(member.getFirstName())
                .middleName(member.getMiddleName())
                .lastName(member.getLastName())
                .phoneNumber(showPhone ? member.getPhoneNumber() : null)
                .branchId(member.getBranchId())
                .branchName(store.branchName(member.getBranchId()))
                .membershipStatus(member.getStatus())
                .accounts(accountSummaries(member.getId()))
                .build();
    }

    public AccountBalanceResponse accountBalance(AccountRecord account) {
        MemberRecord member = store.memberOf(account);
        return new AccountBalanceResponse(account.getAccountNumber(), account.getType(), account.getStatus(),
                account.getCurrentBalance(), account.getAvailableBalance(), member.getId(), member.fullName());
    }

    public TransactionResponse transaction(TransactionRecord transaction) {
        return TransactionResponse.builder()
                .transactionId(transaction.getId())
                .idempotencyKey(transaction.getIdempotencyKey())
                .transactionType(transaction.getType())
                .amount(transaction.getAmount())
                .accountNumber(transaction.getAccountNumber())
                .counterpartyAccountNumber(transaction.getCounterpartyAccountNumber())
                .feeAmount(transaction.getFeeAmount())
                .shareAmount(transaction.getShareAmount())
                .status(transaction.getStatus())
                .description(transaction.getDescription())
                .initiatedByStaffId(transaction.getInitiatedByStaffId())
                .createdAt(transaction.getCreatedAt())
                .postedAt(transaction.getPostedAt())
                .build();
    }

    public CollectorPaymentResponse collectorPayment(TransactionRecord transaction) {
        String memberName = store.findAccount(transaction.getAccountNumber())
                .map(account -> store.memberOf(account).fullName())
                .orElse(null);
        CollectorPaymentType type = transaction.getType() == TransactionType.SHARES
                ? CollectorPaymentType.SHARES : CollectorPaymentType.SAVINGS;
        return new CollectorPaymentResponse(transaction.getId(), transaction.getIdempotencyKey(), type,
                transaction.getAccountNumber(), memberName, transaction.getAmount(), transaction.getStatus(),
                transaction.getFailureReason(), transaction.getCreatedAt(), transaction.getUpdatedAt(),
                transaction.getReceivedAt(), transaction.getPostedAt());
    }

    public CollectorSubmissionResponse submission(SubmissionRecord submission, List<CollectorPaymentResponse> payments) {
        Optional<StaffRecord> collector = store.findStaff(submission.getCollectorStaffId());
        return new CollectorSubmissionResponse(submission.getId(), submission.getCollectorStaffId(),
                collector.map(StaffRecord::fullName).orElse(null), store.branchName(submission.getBranchId()),
                submission.getStatus(), submission.getSubmittedAt(), submission.getPaymentCount(),
                submission.getExpectedAmount(), submission.getFailedCount(), submission.getFailedAmount(),
                submission.getCountedAmount(), submission.getOverageAmount(), submission.getApprovedByStaffId(),
                submission.getApprovedAt(), payments);
    }

    public KycRecordResponse kyc(KycRecord record) {
        MemberRecord member = store.getMembers().get(record.getMemberId());
        return KycRecordResponse.builder()
                .memberId(record.getMemberId())
                .firstName(member.getFirstName())
                .lastName(member.getLastName())
                .documentType(record.getDocumentType())
                .idNumber(record.getIdNumber())
                .status(record.getStatus())
                .reason(record.getReason())
                .verificationMethod(record.getVerificationMethod())
                .reviewedByStaffId(record.getReviewedByStaffId())
                .registeredByStaffId(member.getRegisteredByStaffId())
                .submittedAt(record.getSubmittedAt())
                .verifiedAt(record.getVerifiedAt())
                .build();
    }

    public MemberUpdateProposalResponse proposal(MemberUpdateProposalRecord proposal) {
        MemberRecord member = store.getMembers().get(proposal.getMemberId());
        return new MemberUpdateProposalResponse(proposal.getId(), member.getId(), member.fullNameWithMiddle(),
                store.branchName(member.getBranchId()), proposal.getStatus(),
                new MemberUpdateValues(member.getPhoneNumber(), member.getResidentialAddress(), member.getOccupation()),
                new MemberUpdateValues(proposal.getPhoneNumber(), proposal.getResidentialAddress(), proposal.getOccupation()),
                proposal.getRequestedByStaffId(), proposal.getRequestedAt(), proposal.getReviewedByStaffId(),
                proposal.getReviewedAt(), proposal.getRejectionReason());
    }

    public LoanProductResponse loanProduct(LoanProductRecord product) {
        return new LoanProductResponse(product.getId(), product.getName(), product.getInterestRatePercent(),
                product.getMinAmount(), product.getMaxAmount(), product.getMaxTermMonths(),
                product.getProcessingFeeType(), product.getProcessingFeeValue(), product.getGuarantorsRequired(),
                product.isActive(), product.getUpdatedAt(), product.getUpdatedBy());
    }

    /** guarantors is filled only when one application is opened, as in bankingbackend. */
    public LoanApplicationResponse loanApplication(LoanApplicationRecord application, boolean withGuarantors) {
        MemberRecord member = store.getMembers().get(application.getMemberId());
        LoanProductRecord product = store.getLoanProducts().get(application.getProductId());
        List<LoanGuarantorResponse> guarantors = withGuarantors
                ? application.getGuarantorMemberIds().stream()
                .map(id -> new LoanGuarantorResponse(id, store.getMembers().get(id).fullName()))
                .toList()
                : null;
        return new LoanApplicationResponse(application.getId(), member.getId(), member.fullName(),
                store.branchName(member.getBranchId()), product.getId(), product.getName(),
                application.getRequestedAmount(), application.getTermMonths(), application.getApprovedAmount(),
                application.getPurpose(), application.getStatus(), application.getRejectionReason(),
                application.getAppliedByStaffId(), application.getReviewedByStaffId(), application.getCreatedAt(),
                application.getReviewedAt(), guarantors, application.getLoanId());
    }

    /** installments is null in lists, as in bankingbackend. */
    public LoanResponse loan(LoanRecord loan, boolean withInstallments) {
        BigDecimal paid = BigDecimal.ZERO;
        BigDecimal outstanding = BigDecimal.ZERO;
        BigDecimal overdue = BigDecimal.ZERO;
        for (InstallmentRecord installment : loan.getInstallments()) {
            paid = paid.add(installment.getPaid());
            outstanding = outstanding.add(installment.remaining());
            if (installment.getStatus() == ScheduleStatus.OVERDUE) {
                overdue = overdue.add(installment.remaining());
            }
        }
        MemberRecord member = store.getMembers().get(loan.getMemberId());
        List<LoanInstallmentResponse> installments = withInstallments
                ? loan.getInstallments().stream()
                .map(i -> new LoanInstallmentResponse(i.getNumber(), i.getDueDate(), i.getAmount(), i.getPaid(),
                        i.remaining(), i.getStatus()))
                .toList()
                : null;
        return new LoanResponse(loan.getId(), loan.getApplicationId(), member.getId(), member.fullName(),
                loan.getAccountNumber(), loan.getProductName(), loan.getAmount(), loan.getInterestRatePercent(),
                loan.getTotalInterest(), loan.getAmount().add(loan.getTotalInterest()), loan.getProcessingFee(),
                loan.getTermMonths(), loan.getDisbursementDate(), loan.getMaturityDate(), loan.getStatus(), paid,
                outstanding, overdue, installments);
    }

    public AuditLogEntryResponse audit(AuditRecord entry) {
        return new AuditLogEntryResponse(entry.getId(), entry.getOccurredAt(), entry.getActorStaffId(),
                entry.getAction(), entry.getTargetType(), entry.getTargetId(), entry.getDetails());
    }
}
