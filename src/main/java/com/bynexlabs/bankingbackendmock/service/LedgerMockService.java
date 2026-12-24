package com.bynexlabs.bankingbackendmock.service;

import com.bynexlabs.bankingbackendmock.DTO.ledger.TrialBalanceLine;
import com.bynexlabs.bankingbackendmock.DTO.ledger.TrialBalanceResponse;
import com.bynexlabs.bankingbackendmock.constant.AccountType;
import com.bynexlabs.bankingbackendmock.constant.GL_Category;
import com.bynexlabs.bankingbackendmock.constant.TransactionChannel;
import com.bynexlabs.bankingbackendmock.store.AccountRecord;
import com.bynexlabs.bankingbackendmock.store.LoanRecord;
import com.bynexlabs.bankingbackendmock.store.MockDataStore;
import com.bynexlabs.bankingbackendmock.store.SubmissionRecord;
import com.bynexlabs.bankingbackendmock.store.TransactionRecord;
import com.bynexlabs.bankingbackendmock.util.Money;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * The trial balance. bankingbackend posts journal lines from posting rules kept as data; the mock
 * keeps no journal, so it works the same lines out from the completed transactions using the
 * draft posting rules in the roadmap ("D15 update" and later events).
 */
@Service
@RequiredArgsConstructor
public class LedgerMockService {

    private static final String CASH_ON_HAND = "1010";
    private static final String CASH_WITH_COLLECTORS = "1015";
    private static final String LOANS_RECEIVABLE = "1100";
    private static final String SAVINGS_DEPOSITS = "2010";
    private static final String CURRENT_ACCOUNTS = "2015";
    private static final String CASH_OVERAGES = "2030";
    private static final String SHARE_CAPITAL = "3010";
    private static final String LOAN_INTEREST = "4010";
    private static final String FEE_INCOME = "4020";
    private static final int INTEREST_SCALE = 2;

    private static final List<GlAccount> CHART = List.of(
            new GlAccount(CASH_ON_HAND, "Cash on Hand", GL_Category.ASSET),
            new GlAccount(CASH_WITH_COLLECTORS, "Cash with Collectors", GL_Category.ASSET),
            new GlAccount("1020", "Bank Account", GL_Category.ASSET),
            new GlAccount(LOANS_RECEIVABLE, "Loans Receivable", GL_Category.ASSET),
            new GlAccount(SAVINGS_DEPOSITS, "Members' Savings Deposits", GL_Category.LIABILITY),
            new GlAccount(CURRENT_ACCOUNTS, "Members' Current Accounts", GL_Category.LIABILITY),
            new GlAccount(CASH_OVERAGES, "Cash Overages (Suspense)", GL_Category.LIABILITY),
            new GlAccount(SHARE_CAPITAL, "Share Capital", GL_Category.EQUITY),
            new GlAccount(LOAN_INTEREST, "Loan Interest Income", GL_Category.REVENUE),
            new GlAccount(FEE_INCOME, "Fee and Commission Income", GL_Category.REVENUE),
            new GlAccount("5010", "Salaries and Wages", GL_Category.EXPENSE),
            new GlAccount("5020", "Operating Expenses", GL_Category.EXPENSE));

    private final MockDataStore store;

    public TrialBalanceResponse trialBalance() {
        return store.locked(() -> {
            Map<String, BigDecimal> debits = new LinkedHashMap<>();
            Map<String, BigDecimal> credits = new LinkedHashMap<>();
            store.getTransactions().stream()
                    .filter(TransactionRecord::isCompleted)
                    .forEach(transaction -> post(transaction, debits, credits));
            List<TrialBalanceLine> lines = CHART.stream().map(account -> line(account, debits, credits)).toList();
            BigDecimal totalDebits = sum(debits);
            BigDecimal totalCredits = sum(credits);
            return new TrialBalanceResponse(lines, totalDebits, totalCredits, totalDebits.compareTo(totalCredits) == 0);
        });
    }

    private void post(TransactionRecord transaction, Map<String, BigDecimal> debits, Map<String, BigDecimal> credits) {
        BigDecimal amount = transaction.getAmount();
        BigDecimal fee = Money.zeroIfNull(transaction.getFeeAmount());
        String cash = transaction.getChannel() == TransactionChannel.COLLECTOR ? CASH_WITH_COLLECTORS : CASH_ON_HAND;
        switch (transaction.getType()) {
            case DEPOSIT -> {
                BigDecimal share = Money.zeroIfNull(transaction.getShareAmount());
                add(debits, cash, amount);
                add(credits, SHARE_CAPITAL, share);
                add(credits, memberLiability(transaction.getAccountNumber()), amount.subtract(share));
            }
            case SHARES -> {
                add(debits, cash, amount);
                add(credits, SHARE_CAPITAL, amount);
            }
            case WITHDRAWAL -> {
                add(debits, memberLiability(transaction.getAccountNumber()), amount.add(fee));
                add(credits, CASH_ON_HAND, amount);
                add(credits, FEE_INCOME, fee);
            }
            case TRANSFER -> {
                add(debits, memberLiability(transaction.getAccountNumber()), amount);
                add(credits, memberLiability(transaction.getCounterpartyAccountNumber()), amount);
            }
            case COLLECTOR_HANDOVER -> postHandover(transaction, debits, credits);
            case LOAN_DISBURSEMENT -> {
                add(debits, LOANS_RECEIVABLE, amount);
                add(credits, memberLiability(transaction.getAccountNumber()), amount.subtract(fee));
                add(credits, FEE_INCOME, fee);
            }
            case LOAN_PAYMENT -> postLoanPayment(transaction, debits, credits);
            default -> {
                // No other type is recorded by bankingbackend today (FEE and the old shortage
                // repayment have no posting rules), so nothing is posted for them.
            }
        }
    }

    // Cash counted goes to 1010; up to the expected amount it clears 1015, any surplus goes to 2030.
    private void postHandover(TransactionRecord transaction, Map<String, BigDecimal> debits, Map<String, BigDecimal> credits) {
        BigDecimal counted = transaction.getAmount();
        BigDecimal overage = store.getSubmissions().stream()
                .filter(submission -> transaction.getIdempotencyKey().equals("collector-handover-" + submission.getId()))
                .map(SubmissionRecord::getOverageAmount)
                .findFirst()
                .map(Money::zeroIfNull)
                .orElse(BigDecimal.ZERO);
        add(debits, CASH_ON_HAND, counted);
        add(credits, CASH_WITH_COLLECTORS, counted.subtract(overage));
        add(credits, CASH_OVERAGES, overage);
    }

    // The payment is split between principal and interest in the loan's proportion, as bankingbackend does.
    private void postLoanPayment(TransactionRecord transaction, Map<String, BigDecimal> debits, Map<String, BigDecimal> credits) {
        BigDecimal amount = transaction.getAmount();
        BigDecimal interest = store.getLoans().values().stream()
                .filter(loan -> loan.getAccountNumber().equals(transaction.getAccountNumber()))
                .findFirst()
                .map(loan -> interestPart(loan, amount))
                .orElse(BigDecimal.ZERO);
        add(debits, memberLiability(transaction.getAccountNumber()), amount);
        add(credits, LOANS_RECEIVABLE, amount.subtract(interest));
        add(credits, LOAN_INTEREST, interest);
    }

    private static BigDecimal interestPart(LoanRecord loan, BigDecimal payment) {
        BigDecimal total = loan.getAmount().add(loan.getTotalInterest());
        return payment.multiply(loan.getTotalInterest()).divide(total, INTEREST_SCALE, RoundingMode.HALF_UP);
    }

    private String memberLiability(String accountNumber) {
        AccountType type = store.findAccount(accountNumber).map(AccountRecord::getType).orElse(AccountType.SAVINGS);
        return switch (type) {
            case CURRENT -> CURRENT_ACCOUNTS;
            case SHARES -> SHARE_CAPITAL;
            default -> SAVINGS_DEPOSITS;
        };
    }

    private static TrialBalanceLine line(GlAccount account, Map<String, BigDecimal> debits, Map<String, BigDecimal> credits) {
        BigDecimal debit = debits.getOrDefault(account.code(), BigDecimal.ZERO);
        BigDecimal credit = credits.getOrDefault(account.code(), BigDecimal.ZERO);
        BigDecimal balance = account.debitNormal() ? debit.subtract(credit) : credit.subtract(debit);
        return new TrialBalanceLine(account.code(), account.name(), account.category().name(), debit, credit, balance);
    }

    private static void add(Map<String, BigDecimal> totals, String accountCode, BigDecimal amount) {
        if (amount.signum() != 0) {
            totals.merge(accountCode, amount, BigDecimal::add);
        }
    }

    private static BigDecimal sum(Map<String, BigDecimal> totals) {
        return totals.values().stream().reduce(BigDecimal.ZERO, BigDecimal::add);
    }
}
