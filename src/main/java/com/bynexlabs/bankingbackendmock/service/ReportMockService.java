package com.bynexlabs.bankingbackendmock.service;

import com.bynexlabs.bankingbackendmock.DTO.loan.LoanResponse;
import com.bynexlabs.bankingbackendmock.DTO.report.CollectorCollectionsReport;
import com.bynexlabs.bankingbackendmock.DTO.report.CollectorDayRow;
import com.bynexlabs.bankingbackendmock.DTO.report.CollectorSubmissionRow;
import com.bynexlabs.bankingbackendmock.DTO.report.LoanPortfolioReport;
import com.bynexlabs.bankingbackendmock.DTO.report.LoanPortfolioRow;
import com.bynexlabs.bankingbackendmock.DTO.report.TransactionReport;
import com.bynexlabs.bankingbackendmock.DTO.report.TransactionReportRow;
import com.bynexlabs.bankingbackendmock.DTO.report.TransactionTypeTotal;
import com.bynexlabs.bankingbackendmock.constant.ErrorCode;
import com.bynexlabs.bankingbackendmock.constant.LoanAccountStatus;
import com.bynexlabs.bankingbackendmock.constant.ScheduleStatus;
import com.bynexlabs.bankingbackendmock.constant.TransactionChannel;
import com.bynexlabs.bankingbackendmock.constant.TransactionStatus;
import com.bynexlabs.bankingbackendmock.constant.TransactionType;
import com.bynexlabs.bankingbackendmock.exception.BadRequestException;
import com.bynexlabs.bankingbackendmock.exception.ForbiddenException;
import com.bynexlabs.bankingbackendmock.exception.ResourceNotFoundException;
import com.bynexlabs.bankingbackendmock.store.InstallmentRecord;
import com.bynexlabs.bankingbackendmock.store.LoanRecord;
import com.bynexlabs.bankingbackendmock.store.MockDataStore;
import com.bynexlabs.bankingbackendmock.store.StaffRecord;
import com.bynexlabs.bankingbackendmock.store.SubmissionRecord;
import com.bynexlabs.bankingbackendmock.store.TransactionRecord;
import com.bynexlabs.bankingbackendmock.util.Money;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.TreeMap;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * The three office reports (owner decisions 2026-11-24): completed transactions, collectors'
 * collections and the loan portfolio. Managers see every branch or one; agents only their
 * own. A transaction belongs to its member's branch; a cash handover to its collector's branch.
 */
@Service
@RequiredArgsConstructor
public class ReportMockService {

    private final MockDataStore store;
    private final ResponseMapper mapper;
    private final Clock clock;

    public TransactionReport transactions(LocalDate from, LocalDate to, UUID branchId, StaffRecord viewer,
                                          boolean viewerIsAdmin) {
        requireRange(from, to);
        return store.locked(() -> {
            UUID branch = scope(branchId, viewer, viewerIsAdmin);
            List<TransactionRecord> completed = store.getTransactions().stream()
                    .filter(transaction -> transaction.getStatus() == TransactionStatus.COMPLETED)
                    .filter(transaction -> inRange(transaction.getCreatedAt().toLocalDate(), from, to))
                    .filter(transaction -> branch == null || branch.equals(branchOf(transaction)))
                    .toList();
            Map<String, List<TransactionRecord>> groups = completed.stream().collect(Collectors.groupingBy(
                    transaction -> transaction.getCreatedAt().toLocalDate() + "|" + store.branchName(branchOf(transaction))
                            + "|" + transaction.getType().name(), TreeMap::new, Collectors.toList()));
            List<TransactionReportRow> rows = groups.values().stream().map(this::reportRow).toList();
            Map<TransactionType, List<TransactionRecord>> byType = completed.stream()
                    .collect(Collectors.groupingBy(TransactionRecord::getType, TreeMap::new, Collectors.toList()));
            List<TransactionTypeTotal> totals = byType.entrySet().stream()
                    .map(entry -> new TransactionTypeTotal(entry.getKey(), entry.getValue().size(),
                            sumAmounts(entry.getValue()), sumFees(entry.getValue())))
                    .toList();
            return new TransactionReport(from, to, branch, store.branchName(branch), rows, totals, completed.size(),
                    sumAmounts(completed), sumFees(completed));
        });
    }

    public CollectorCollectionsReport collectorCollections(LocalDate from, LocalDate to, UUID branchId,
                                                           StaffRecord viewer, boolean viewerIsAdmin) {
        requireRange(from, to);
        return store.locked(() -> {
            UUID branch = scope(branchId, viewer, viewerIsAdmin);
            List<TransactionRecord> payments = store.getTransactions().stream()
                    .filter(transaction -> transaction.getChannel() == TransactionChannel.COLLECTOR)
                    .filter(transaction -> inRange(transaction.getCreatedAt().toLocalDate(), from, to))
                    .filter(transaction -> branch == null || branch.equals(collectorBranch(transaction.getInitiatedByStaffId())))
                    .toList();
            Map<String, List<TransactionRecord>> byDayAndCollector = payments.stream().collect(Collectors.groupingBy(
                    payment -> payment.getCreatedAt().toLocalDate() + "|" + payment.getInitiatedByStaffId(),
                    TreeMap::new, Collectors.toList()));
            List<CollectorDayRow> days = byDayAndCollector.values().stream().map(this::dayRow).toList();
            List<SubmissionRecord> submissions = store.getSubmissions().stream()
                    .filter(submission -> inRange(submission.getSubmittedAt().toLocalDate(), from, to))
                    .filter(submission -> branch == null || branch.equals(submission.getBranchId()))
                    .sorted(Comparator.comparing(SubmissionRecord::getSubmittedAt))
                    .toList();
            BigDecimal collected = sumAmounts(payments.stream().filter(TransactionRecord::isCompleted).toList());
            BigDecimal expected = sum(submissions.stream().map(SubmissionRecord::getExpectedAmount).toList());
            BigDecimal counted = sum(submissions.stream().map(SubmissionRecord::getCountedAmount).toList());
            BigDecimal surplus = sum(submissions.stream().map(SubmissionRecord::getOverageAmount).toList());
            return new CollectorCollectionsReport(from, to, branch, store.branchName(branch), days,
                    submissions.stream().map(this::submissionRow).toList(), collected, expected, counted, surplus);
        });
    }

    public LoanPortfolioReport loanPortfolio(UUID branchId, StaffRecord viewer, boolean viewerIsAdmin) {
        return store.locked(() -> {
            UUID branch = scope(branchId, viewer, viewerIsAdmin);
            List<LoanPortfolioRow> rows = store.getLoans().values().stream()
                    .filter(loan -> loan.getStatus() == LoanAccountStatus.ACTIVE)
                    .filter(loan -> branch == null || branch.equals(store.getMembers().get(loan.getMemberId()).getBranchId()))
                    .sorted(Comparator.comparing(LoanRecord::getDisbursementDate))
                    .map(this::portfolioRow)
                    .toList();
            BigDecimal lent = sum(rows.stream().map(LoanPortfolioRow::amount).toList());
            BigDecimal outstanding = sum(rows.stream().map(LoanPortfolioRow::outstanding).toList());
            BigDecimal overdue = sum(rows.stream().map(LoanPortfolioRow::overdue).toList());
            int overdueLoans = (int) rows.stream().filter(row -> row.overdue().signum() > 0).count();
            return new LoanPortfolioReport(LocalDateTime.now(clock), branch, store.branchName(branch), rows, rows.size(),
                    overdueLoans, lent, outstanding, overdue);
        });
    }

    // Managers: every branch, or the one asked for. Agents: their own branch only.
    private UUID scope(UUID branchId, StaffRecord viewer, boolean viewerIsAdmin) {
        if (viewerIsAdmin) {
            if (branchId != null && store.findBranch(branchId).isEmpty()) {
                throw new ResourceNotFoundException(ErrorCode.BRANCH_NOT_FOUND, "Branch not found");
            }
            return branchId;
        }
        if (viewer.getBranchId() == null) {
            throw new ForbiddenException(ErrorCode.NO_BRANCH_ASSIGNED, "Your account has no branch");
        }
        if (branchId != null && !branchId.equals(viewer.getBranchId())) {
            throw new ForbiddenException(ErrorCode.OTHER_BRANCH_NOT_ALLOWED, "Agents can only see their own branch's reports");
        }
        return viewer.getBranchId();
    }

    private UUID branchOf(TransactionRecord transaction) {
        if (transaction.getType() == TransactionType.COLLECTOR_HANDOVER) {
            return collectorBranch(transaction.getCollectorStaffId());
        }
        return store.findAccount(transaction.getAccountNumber())
                .map(account -> store.memberOf(account).getBranchId())
                .orElse(null);
    }

    private UUID collectorBranch(String staffId) {
        return store.findStaff(staffId).map(StaffRecord::getBranchId).orElse(null);
    }

    private TransactionReportRow reportRow(List<TransactionRecord> group) {
        TransactionRecord first = group.get(0);
        UUID branch = branchOf(first);
        return new TransactionReportRow(first.getCreatedAt().toLocalDate(), branch, store.branchName(branch),
                first.getType(), group.size(), sumAmounts(group), sumFees(group));
    }

    private CollectorDayRow dayRow(List<TransactionRecord> group) {
        TransactionRecord first = group.get(0);
        StaffRecord collector = store.findStaff(first.getInitiatedByStaffId()).orElse(null);
        List<TransactionRecord> completed = group.stream().filter(TransactionRecord::isCompleted).toList();
        List<TransactionRecord> failed = group.stream().filter(payment -> !payment.isCompleted()).toList();
        return new CollectorDayRow(first.getCreatedAt().toLocalDate(), first.getInitiatedByStaffId(),
                collector == null ? null : collector.fullName(),
                collector == null ? null : store.branchName(collector.getBranchId()),
                completed.size(), sumAmounts(completed), failed.size(), sumAmounts(failed));
    }

    private CollectorSubmissionRow submissionRow(SubmissionRecord submission) {
        String collectorName = store.findStaff(submission.getCollectorStaffId()).map(StaffRecord::fullName).orElse(null);
        return new CollectorSubmissionRow(submission.getSubmittedAt(), submission.getCollectorStaffId(), collectorName,
                store.branchName(submission.getBranchId()), submission.getPaymentCount(), submission.getExpectedAmount(),
                submission.getFailedCount(), submission.getCountedAmount(), submission.getOverageAmount(),
                submission.getStatus(), submission.getApprovedByStaffId(), submission.getApprovedAt());
    }

    private LoanPortfolioRow portfolioRow(LoanRecord loan) {
        LoanResponse figures = mapper.loan(loan, false);
        LocalDate nextDue = loan.getInstallments().stream()
                .filter(installment -> installment.getStatus() != ScheduleStatus.PAID)
                .map(InstallmentRecord::getDueDate)
                .min(Comparator.naturalOrder())
                .orElse(null);
        return new LoanPortfolioRow(loan.getId(), loan.getMemberId(), figures.memberName(),
                store.branchName(store.getMembers().get(loan.getMemberId()).getBranchId()), loan.getProductName(),
                loan.getDisbursementDate(), loan.getAmount(), figures.totalToRepay(), figures.paid(),
                figures.outstanding(), figures.overdue(), nextDue);
    }

    private static void requireRange(LocalDate from, LocalDate to) {
        if (from == null || to == null) {
            throw new BadRequestException(ErrorCode.DATE_RANGE_REQUIRED, "from and to dates are required");
        }
        if (from.isAfter(to)) {
            throw new BadRequestException(ErrorCode.DATE_RANGE_INVALID, "from can't be after to");
        }
    }

    private static boolean inRange(LocalDate day, LocalDate from, LocalDate to) {
        return !day.isBefore(from) && !day.isAfter(to);
    }

    private static BigDecimal sumAmounts(List<TransactionRecord> transactions) {
        return sum(transactions.stream().map(TransactionRecord::getAmount).toList());
    }

    private static BigDecimal sumFees(List<TransactionRecord> transactions) {
        return sum(transactions.stream().map(TransactionRecord::getFeeAmount).toList());
    }

    private static BigDecimal sum(List<BigDecimal> amounts) {
        return amounts.stream().filter(Objects::nonNull).reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    /** Lines for the report PDFs. */
    public List<String> transactionLines(TransactionReport report) {
        List<String> lines = new ArrayList<>(header(report.from(), report.to(), report.branchName()));
        report.rows().forEach(row -> lines.add(row.date() + "  " + row.branchName() + "  " + row.type() + "  x"
                + row.count() + "  GHS " + Money.ghs(row.amount()) + "  fees GHS " + Money.ghs(row.fees())));
        lines.add("");
        lines.add("Total: " + report.count() + " transactions, GHS " + Money.ghs(report.amount()) + ", fees GHS "
                + Money.ghs(report.fees()));
        return lines;
    }

    public List<String> collectorLines(CollectorCollectionsReport report) {
        List<String> lines = new ArrayList<>(header(report.from(), report.to(), report.branchName()));
        report.days().forEach(day -> lines.add(day.date() + "  " + day.collectorName() + "  " + day.payments()
                + " payments  GHS " + Money.ghs(day.amount()) + "  failed " + day.failedPayments()));
        lines.add("");
        report.submissions().forEach(row -> lines.add("Submitted " + row.submittedAt() + "  " + row.collectorName()
                + "  expected GHS " + Money.ghs(row.expected()) + "  " + row.status()));
        lines.add("");
        lines.add("Collected GHS " + Money.ghs(report.collected()) + ", counted GHS " + Money.ghs(report.counted())
                + ", surplus GHS " + Money.ghs(report.surplus()));
        return lines;
    }

    public List<String> portfolioLines(LoanPortfolioReport report) {
        List<String> lines = new ArrayList<>();
        lines.add("As of " + report.asOf() + (report.branchName() == null ? ", all branches" : ", " + report.branchName()));
        lines.add("");
        report.loans().forEach(row -> lines.add(row.memberName() + "  " + row.productName() + "  GHS "
                + Money.ghs(row.amount()) + "  outstanding GHS " + Money.ghs(row.outstanding()) + "  overdue GHS "
                + Money.ghs(row.overdue()) + "  next due " + row.nextDueDate()));
        lines.add("");
        lines.add(report.activeLoans() + " loans, " + report.overdueLoans() + " overdue; lent GHS "
                + Money.ghs(report.amountLent()) + ", outstanding GHS " + Money.ghs(report.outstanding()));
        return lines;
    }

    private static List<String> header(LocalDate from, LocalDate to, String branchName) {
        return List.of(from + " to " + to + (branchName == null ? ", all branches" : ", " + branchName), "");
    }
}
