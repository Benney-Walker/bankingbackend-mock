package com.bynexlabs.bankingbackendmock.service;

import com.bynexlabs.bankingbackendmock.DTO.statement.AccountStatement;
import com.bynexlabs.bankingbackendmock.DTO.statement.StatementLine;
import com.bynexlabs.bankingbackendmock.config.MockProperties;
import com.bynexlabs.bankingbackendmock.constant.AuditAction;
import com.bynexlabs.bankingbackendmock.constant.AuditTargetType;
import com.bynexlabs.bankingbackendmock.constant.ErrorCode;
import com.bynexlabs.bankingbackendmock.constant.TransactionChannel;
import com.bynexlabs.bankingbackendmock.exception.BadRequestException;
import com.bynexlabs.bankingbackendmock.exception.ForbiddenException;
import com.bynexlabs.bankingbackendmock.exception.ResourceNotFoundException;
import com.bynexlabs.bankingbackendmock.store.AccountRecord;
import com.bynexlabs.bankingbackendmock.store.MemberRecord;
import com.bynexlabs.bankingbackendmock.store.MockDataStore;
import com.bynexlabs.bankingbackendmock.store.StaffRecord;
import com.bynexlabs.bankingbackendmock.store.TransactionRecord;
import com.bynexlabs.bankingbackendmock.util.MinimalPdfWriter;
import com.bynexlabs.bankingbackendmock.util.Money;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Objects;

/**
 * Account statements (owner decisions 2026-11-23): opening balance worked back from today's,
 * one line per movement with the running balance, totals in and out. The figures follow
 * bankingbackend's AccountStatementService; the PDF is plain text instead of the Jasper layout.
 */
@Service
@RequiredArgsConstructor
public class StatementMockService {

    private static final DateTimeFormatter LINE_DATE = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");

    private final MockDataStore store;
    private final MockProperties properties;
    private final AuditMockService auditService;
    private final Clock clock;

    public byte[] statementPdf(String accountNumber, LocalDate from, LocalDate to, StaffRecord viewer,
                               boolean viewerIsAdmin) {
        AccountStatement statement = statement(accountNumber, from, to, viewer, viewerIsAdmin);
        return MinimalPdfWriter.write(statement.creditUnionName() + " - Account statement", lines(statement));
    }

    AccountStatement statement(String accountNumber, LocalDate from, LocalDate to, StaffRecord viewer,
                               boolean viewerIsAdmin) {
        if (from == null || to == null) {
            throw new BadRequestException(ErrorCode.DATE_RANGE_REQUIRED, "from and to dates are required");
        }
        if (from.isAfter(to)) {
            throw new BadRequestException(ErrorCode.DATE_RANGE_INVALID, "from can't be after to");
        }
        if (accountNumber == null || accountNumber.isBlank()) {
            throw new BadRequestException(ErrorCode.ACCOUNT_NUMBER_REQUIRED, "Account number is required");
        }
        return store.locked(() -> {
            AccountRecord account = store.findAccount(accountNumber)
                    .orElseThrow(() -> new ResourceNotFoundException(ErrorCode.ACCOUNT_NOT_FOUND, "Account not found"));
            MemberRecord member = store.memberOf(account);
            if (!viewerIsAdmin && !Objects.equals(member.getBranchId(), viewer.getBranchId())) {
                throw new ForbiddenException(ErrorCode.MEMBER_NOT_IN_YOUR_BRANCH, "This member is from another branch");
            }
            AccountStatement statement = build(account, member, from, to);
            auditService.record(viewer.getStaffId(), AuditAction.ACCOUNT_STATEMENT_GENERATED, AuditTargetType.ACCOUNT,
                    account.getAccountNumber(), from + " to " + to);
            return statement;
        });
    }

    private AccountStatement build(AccountRecord account, MemberRecord member, LocalDate from, LocalDate to) {
        LocalDateTime start = from.atStartOfDay();
        LocalDateTime end = to.plusDays(1).atStartOfDay();
        List<TransactionRecord> since = store.getTransactions().stream()
                .filter(TransactionRecord::isCompleted)
                .filter(transaction -> transaction.touches(account.getAccountNumber()))
                .filter(transaction -> !transaction.getCreatedAt().isBefore(start))
                .sorted(Comparator.comparing(TransactionRecord::getCreatedAt))
                .toList();
        BigDecimal opening = account.getCurrentBalance();
        for (TransactionRecord transaction : since) {
            for (StatementMovement movement : movements(transaction, account.getAccountNumber())) {
                opening = opening.subtract(movement.amount());
            }
        }
        List<StatementLine> lines = new ArrayList<>();
        BigDecimal balance = opening;
        BigDecimal totalIn = BigDecimal.ZERO;
        BigDecimal totalOut = BigDecimal.ZERO;
        for (TransactionRecord transaction : since) {
            if (!transaction.getCreatedAt().isBefore(end)) {
                break;
            }
            String date = transaction.getCreatedAt().format(LINE_DATE);
            for (StatementMovement movement : movements(transaction, account.getAccountNumber())) {
                balance = balance.add(movement.amount());
                if (movement.amount().signum() < 0) {
                    totalOut = totalOut.add(movement.amount().negate());
                    lines.add(new StatementLine(date, movement.details(), movement.amount().negate(), null, balance));
                } else {
                    totalIn = totalIn.add(movement.amount());
                    lines.add(new StatementLine(date, movement.details(), null, movement.amount(), balance));
                }
            }
        }
        String branchName = Objects.toString(store.branchName(member.getBranchId()), "");
        return new AccountStatement(properties.creditUnionName(), branchName, member.fullName(),
                account.getAccountNumber(), label(account.getType().name()), from, to, LocalDateTime.now(clock),
                opening, totalIn, totalOut, balance, lines);
    }

    // The same wording as bankingbackend's statement lines.
    private static List<StatementMovement> movements(TransactionRecord transaction, String accountNumber) {
        boolean main = accountNumber.equals(transaction.getAccountNumber());
        boolean collector = transaction.getChannel() == TransactionChannel.COLLECTOR;
        String note = transaction.getDescription() == null || transaction.getDescription().isBlank()
                ? "" : " - " + transaction.getDescription().trim();
        BigDecimal amount = transaction.getAmount();
        BigDecimal share = Money.zeroIfNull(transaction.getShareAmount());
        BigDecimal fee = Money.zeroIfNull(transaction.getFeeAmount());
        if (!main) {
            return switch (transaction.getType()) {
                case DEPOSIT -> List.of(new StatementMovement("Shares from first deposit", share));
                case TRANSFER -> List.of(new StatementMovement("Transfer from " + transaction.getAccountNumber() + note, amount));
                default -> List.of();
            };
        }
        return switch (transaction.getType()) {
            case DEPOSIT -> share.signum() > 0
                    ? List.of(new StatementMovement("First deposit (GHS " + Money.ghs(share) + " to shares)" + note,
                    amount.subtract(share)))
                    : List.of(new StatementMovement((collector ? "Deposit by collector" : "Deposit") + note, amount));
            case SHARES -> List.of(new StatementMovement(
                    (collector ? "Share purchase by collector" : "Share purchase") + note, amount));
            case WITHDRAWAL -> withFee("Withdrawal" + note, amount.negate(), "Withdrawal fee", fee);
            case TRANSFER -> List.of(new StatementMovement("Transfer to "
                    + Objects.toString(transaction.getCounterpartyAccountNumber(), "") + note, amount.negate()));
            case LOAN_DISBURSEMENT -> withFee("Loan paid in" + note, amount, "Loan processing fee", fee);
            case LOAN_PAYMENT -> List.of(new StatementMovement("Loan repayment" + note, amount.negate()));
            default -> List.of();
        };
    }

    private static List<StatementMovement> withFee(String details, BigDecimal amount, String feeDetails, BigDecimal fee) {
        if (fee.signum() > 0) {
            return List.of(new StatementMovement(details, amount), new StatementMovement(feeDetails, fee.negate()));
        }
        return List.of(new StatementMovement(details, amount));
    }

    private static String label(String accountType) {
        return accountType.charAt(0) + accountType.substring(1).toLowerCase(Locale.ENGLISH);
    }

    private static List<String> lines(AccountStatement statement) {
        List<String> lines = new ArrayList<>();
        lines.add(statement.branchName() + " branch    Generated " + statement.generatedAt().format(LINE_DATE));
        lines.add(statement.memberName() + "    " + statement.accountType() + " account " + statement.accountNumber());
        lines.add("Period " + statement.from() + " to " + statement.to());
        lines.add("Opening balance GHS " + Money.ghs(statement.openingBalance()));
        lines.add("");
        for (StatementLine line : statement.lines()) {
            String movement = line.getMoneyIn() != null
                    ? "in GHS " + Money.ghs(line.getMoneyIn()) : "out GHS " + Money.ghs(line.getMoneyOut());
            lines.add(line.getDate() + "  " + line.getDetails() + "  " + movement + "  balance GHS "
                    + Money.ghs(line.getBalance()));
        }
        lines.add("");
        lines.add("Money in GHS " + Money.ghs(statement.totalIn()) + "    Money out GHS " + Money.ghs(statement.totalOut()));
        lines.add("Closing balance GHS " + Money.ghs(statement.closingBalance()));
        lines.add("Mock backend: test data, not a real statement");
        return lines;
    }
}
