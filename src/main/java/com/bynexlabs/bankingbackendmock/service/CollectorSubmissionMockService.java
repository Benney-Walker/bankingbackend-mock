package com.bynexlabs.bankingbackendmock.service;

import com.bynexlabs.bankingbackendmock.DTO.collector.CollectorPaymentResponse;
import com.bynexlabs.bankingbackendmock.DTO.collector.CollectorSubmissionResponse;
import com.bynexlabs.bankingbackendmock.DTO.common.PageResponse;
import com.bynexlabs.bankingbackendmock.enums.CollectorSubmissionStatus;
import com.bynexlabs.bankingbackendmock.enums.TransactionChannel;
import com.bynexlabs.bankingbackendmock.enums.TransactionStatus;
import com.bynexlabs.bankingbackendmock.enums.TransactionType;
import com.bynexlabs.bankingbackendmock.exception.BadRequestException;
import com.bynexlabs.bankingbackendmock.exception.ConflictException;
import com.bynexlabs.bankingbackendmock.exception.ForbiddenException;
import com.bynexlabs.bankingbackendmock.exception.ResourceNotFoundException;
import com.bynexlabs.bankingbackendmock.store.MockDataStore;
import com.bynexlabs.bankingbackendmock.store.StaffRecord;
import com.bynexlabs.bankingbackendmock.store.SubmissionRecord;
import com.bynexlabs.bankingbackendmock.store.TransactionRecord;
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
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * The collector's daily submission (owner decisions 2026-11-15 and 2026-11-23): submitting closes
 * the day and covers every payment not yet handed in; the branch's agent or an administrator
 * approves with the cash counted; a shortage can't be approved; approval signs the collector out
 * until tomorrow.
 */
@Service
@RequiredArgsConstructor
public class CollectorSubmissionMockService {

    private static final DateTimeFormatter DATE_TIME = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");

    private final MockDataStore store;
    private final ResponseMapper mapper;
    private final SessionMockService sessionService;
    private final Clock clock;

    /** Closes the collector's day. Submitting again while waiting returns the same submission. */
    public CollectorSubmissionResponse submit(StaffRecord collector) {
        return store.locked(() -> {
            Optional<SubmissionRecord> open = openSubmission(collector.getStaffId());
            if (open.isPresent()) {
                return mapper.submission(open.get(), null);
            }
            LocalDateTime now = LocalDateTime.now(clock);
            if (closedOn(collector.getStaffId(), now.toLocalDate())) {
                throw new ConflictException("Your collections for today have already been approved");
            }
            List<TransactionRecord> payments = unsubmittedPayments(collector.getStaffId());
            SubmissionRecord submission = SubmissionRecord.builder()
                    .id(UUID.randomUUID())
                    .collectorStaffId(collector.getStaffId())
                    .branchId(collector.getBranchId())
                    .status(CollectorSubmissionStatus.SUBMITTED)
                    .submittedAt(now)
                    .paymentCount((int) payments.stream().filter(TransactionRecord::isCompleted).count())
                    .expectedAmount(total(payments, true))
                    .failedCount((int) payments.stream().filter(payment -> !payment.isCompleted()).count())
                    .failedAmount(total(payments, false))
                    .build();
            store.getSubmissions().add(submission);
            payments.forEach(payment -> payment.setSubmissionId(submission.getId()));
            return mapper.submission(submission, null);
        });
    }

    /** The collector's own submissions, newest first. */
    public PageResponse<CollectorSubmissionResponse> ownSubmissions(StaffRecord collector, int page, int size) {
        RequestChecks.requireValidPage(page, size);
        return store.locked(() -> Paging.page(store.getSubmissions().stream()
                .filter(submission -> submission.getCollectorStaffId().equals(collector.getStaffId()))
                .sorted(Comparator.comparing(SubmissionRecord::getSubmittedAt).reversed())
                .map(submission -> mapper.submission(submission, null))
                .toList(), page, size));
    }

    /** Office list: administrators see every branch, agents their own. Newest first. */
    public PageResponse<CollectorSubmissionResponse> list(CollectorSubmissionStatus status, int page, int size,
                                                          StaffRecord viewer, boolean viewerIsAdmin) {
        RequestChecks.requireValidPage(page, size);
        return store.locked(() -> Paging.page(store.getSubmissions().stream()
                .filter(submission -> submission.getStatus() == status)
                .filter(submission -> viewerIsAdmin || submission.getBranchId().equals(viewer.getBranchId()))
                .sorted(Comparator.comparing(SubmissionRecord::getSubmittedAt).reversed())
                .map(submission -> mapper.submission(submission, null))
                .toList(), page, size));
    }

    /** One submission with its payments. */
    public CollectorSubmissionResponse get(UUID submissionId, StaffRecord viewer, boolean viewerIsAdmin) {
        return store.locked(() -> {
            SubmissionRecord submission = findSubmission(submissionId);
            requireReviewerBranch(submission, viewer, viewerIsAdmin);
            return mapper.submission(submission, paymentsOf(submission));
        });
    }

    public CollectorSubmissionResponse approve(UUID submissionId, BigDecimal countedAmount, StaffRecord approver,
                                               boolean approverIsAdmin) {
        BigDecimal counted = requireValidCounted(countedAmount);
        return store.locked(() -> {
            SubmissionRecord submission = findSubmission(submissionId);
            requireReviewerBranch(submission, approver, approverIsAdmin);
            if (submission.getStatus() == CollectorSubmissionStatus.APPROVED) {
                if (submission.getCountedAmount().compareTo(counted) == 0) {
                    return mapper.submission(submission, paymentsOf(submission));
                }
                throw new ConflictException("This submission was already approved with GHS "
                        + Money.ghs(submission.getCountedAmount()) + " counted");
            }
            BigDecimal expected = submission.getExpectedAmount();
            if (counted.compareTo(expected) < 0) {
                throw new ConflictException("The cash counted is GHS " + Money.ghs(expected.subtract(counted))
                        + " short of the expected GHS " + Money.ghs(expected)
                        + ". The collector must hand in the full amount before this can be approved");
            }
            LocalDateTime now = LocalDateTime.now(clock);
            if (counted.signum() > 0) {
                store.getTransactions().add(handover(submission, counted, approver, now));
            }
            submission.setStatus(CollectorSubmissionStatus.APPROVED);
            submission.setCountedAmount(counted);
            submission.setOverageAmount(counted.subtract(expected));
            submission.setApprovedByStaffId(approver.getStaffId());
            submission.setApprovedAt(now);
            // Approval signs the collector out; sign-in stays closed until tomorrow.
            sessionService.endAll(submission.getCollectorStaffId());
            return mapper.submission(submission, paymentsOf(submission));
        });
    }

    /** Called before a payment is recorded: refused once the day is closed. Inside the store's lock. */
    public void requireCanRecord(StaffRecord collector) {
        if (openSubmission(collector.getStaffId()).isPresent()) {
            throw new ConflictException("You've submitted your collections for the day. "
                    + "No more payments can be recorded until they're approved");
        }
        if (closedOn(collector.getStaffId(), LocalDate.now(clock))) {
            throw new ConflictException("Your collections for today have been approved. You can record again tomorrow");
        }
    }

    /** A payment the phone created before the latest submission belongs to a day already handed in. */
    public void requireCreatedAfterLastSubmission(StaffRecord collector, LocalDateTime createdAt) {
        store.getSubmissions().stream()
                .filter(submission -> submission.getCollectorStaffId().equals(collector.getStaffId()))
                .max(Comparator.comparing(SubmissionRecord::getSubmittedAt))
                .filter(last -> !createdAt.isAfter(last.getSubmittedAt()))
                .ifPresent(last -> {
                    throw new ConflictException("This payment was recorded before your submission of "
                            + last.getSubmittedAt().format(DATE_TIME) + " and can't be added to it now. See the office");
                });
    }

    /** True once the collector's submission made today has been approved. Inside the store's lock. */
    public boolean isClosedForToday(String collectorStaffId) {
        return closedOn(collectorStaffId, LocalDate.now(clock));
    }

    private boolean closedOn(String collectorStaffId, LocalDate day) {
        return store.getSubmissions().stream()
                .anyMatch(submission -> submission.getCollectorStaffId().equals(collectorStaffId)
                        && submission.getStatus() == CollectorSubmissionStatus.APPROVED
                        && submission.getSubmittedAt().toLocalDate().equals(day));
    }

    private Optional<SubmissionRecord> openSubmission(String collectorStaffId) {
        return store.getSubmissions().stream()
                .filter(submission -> submission.getCollectorStaffId().equals(collectorStaffId)
                        && submission.getStatus() == CollectorSubmissionStatus.SUBMITTED)
                .findFirst();
    }

    private List<TransactionRecord> unsubmittedPayments(String collectorStaffId) {
        return store.getTransactions().stream()
                .filter(transaction -> transaction.getChannel() == TransactionChannel.COLLECTOR
                        && collectorStaffId.equals(transaction.getInitiatedByStaffId())
                        && transaction.getSubmissionId() == null)
                .toList();
    }

    private List<CollectorPaymentResponse> paymentsOf(SubmissionRecord submission) {
        return store.getTransactions().stream()
                .filter(transaction -> submission.getId().equals(transaction.getSubmissionId()))
                .sorted(Comparator.comparing(TransactionRecord::getCreatedAt).reversed())
                .map(mapper::collectorPayment)
                .toList();
    }

    private static BigDecimal total(List<TransactionRecord> payments, boolean completed) {
        return payments.stream()
                .filter(payment -> payment.isCompleted() == completed)
                .map(TransactionRecord::getAmount)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    private TransactionRecord handover(SubmissionRecord submission, BigDecimal counted, StaffRecord approver,
                                       LocalDateTime now) {
        return TransactionRecord.builder()
                .id(UUID.randomUUID())
                .idempotencyKey("collector-handover-" + submission.getId())
                .type(TransactionType.COLLECTOR_HANDOVER)
                .amount(counted)
                .status(TransactionStatus.COMPLETED)
                .initiatedByStaffId(approver.getStaffId())
                .collectorStaffId(submission.getCollectorStaffId())
                .channel(TransactionChannel.OFFICE)
                .description("Cash handed in by collector " + submission.getCollectorStaffId())
                .createdAt(now)
                .postedAt(now)
                .build();
    }

    private SubmissionRecord findSubmission(UUID submissionId) {
        return store.getSubmissions().stream()
                .filter(submission -> submission.getId().equals(submissionId))
                .findFirst()
                .orElseThrow(() -> new ResourceNotFoundException("Submission not found"));
    }

    private static void requireReviewerBranch(SubmissionRecord submission, StaffRecord reviewer, boolean reviewerIsAdmin) {
        if (!reviewerIsAdmin && !submission.getBranchId().equals(reviewer.getBranchId())) {
            throw new ForbiddenException("This submission is from another branch");
        }
    }

    private static BigDecimal requireValidCounted(BigDecimal counted) {
        if (counted == null) {
            throw new BadRequestException("countedAmount is required");
        }
        if (counted.signum() < 0) {
            throw new BadRequestException("countedAmount can't be negative");
        }
        return counted;
    }
}
