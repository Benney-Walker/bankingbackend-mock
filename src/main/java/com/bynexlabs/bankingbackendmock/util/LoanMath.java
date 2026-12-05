package com.bynexlabs.bankingbackendmock.util;

import com.bynexlabs.bankingbackendmock.enums.LoanFeeType;
import com.bynexlabs.bankingbackendmock.enums.ScheduleStatus;
import com.bynexlabs.bankingbackendmock.store.InstallmentRecord;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/**
 * bankingbackend's LoanRules formulas (owner decisions 2026-11-24): flat interest at a yearly
 * rate, fee flat or a percentage, equal monthly installments rounded down with the last carrying
 * the rest. Installments keep only totals here; the principal and interest split is a ledger detail.
 */
public final class LoanMath {

    private static final BigDecimal HUNDRED = new BigDecimal("100");
    private static final BigDecimal MONTHS_IN_YEAR = new BigDecimal("12");
    private static final int MONEY_SCALE = 2;

    private LoanMath() {
    }

    /** yearlyRate as a fraction (0.12 for 12%). */
    public static BigDecimal totalInterest(BigDecimal amount, BigDecimal yearlyRate, int months) {
        return amount.multiply(yearlyRate).multiply(BigDecimal.valueOf(months))
                .divide(MONTHS_IN_YEAR, MONEY_SCALE, RoundingMode.HALF_UP);
    }

    public static BigDecimal processingFee(LoanFeeType type, BigDecimal value, BigDecimal amount) {
        if (type == LoanFeeType.PERCENTAGE) {
            return amount.multiply(value).divide(HUNDRED, MONEY_SCALE, RoundingMode.HALF_UP);
        }
        return value;
    }

    public static List<InstallmentRecord> schedule(BigDecimal amount, BigDecimal totalInterest, int months,
                                                   LocalDate payoutDate) {
        BigDecimal count = BigDecimal.valueOf(months);
        BigDecimal principalEach = amount.divide(count, MONEY_SCALE, RoundingMode.DOWN);
        BigDecimal interestEach = totalInterest.divide(count, MONEY_SCALE, RoundingMode.DOWN);
        List<InstallmentRecord> installments = new ArrayList<>();
        BigDecimal principalSoFar = BigDecimal.ZERO;
        BigDecimal interestSoFar = BigDecimal.ZERO;
        for (int number = 1; number <= months; number++) {
            boolean last = number == months;
            BigDecimal principal = last ? amount.subtract(principalSoFar) : principalEach;
            BigDecimal interest = last ? totalInterest.subtract(interestSoFar) : interestEach;
            installments.add(InstallmentRecord.builder()
                    .number(number)
                    .dueDate(payoutDate.plusMonths(number))
                    .amount(principal.add(interest))
                    .paid(BigDecimal.ZERO)
                    .status(ScheduleStatus.PENDING)
                    .build());
            principalSoFar = principalSoFar.add(principal);
            interestSoFar = interestSoFar.add(interest);
        }
        return installments;
    }
}
