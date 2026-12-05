package com.bynexlabs.bankingbackendmock.util;

import java.math.BigDecimal;
import java.math.RoundingMode;

/** Money helpers shared by the services, matching bankingbackend's wording and rounding. */
public final class Money {

    public static final int MAX_SCALE = 4;
    private static final int DISPLAY_SCALE = 2;
    private static final BigDecimal MAX_AMOUNT = new BigDecimal("999999999999999.9999");

    private Money() {
    }

    /** "1234.50", as bankingbackend writes amounts in its messages. */
    public static String ghs(BigDecimal amount) {
        return amount.setScale(DISPLAY_SCALE, RoundingMode.HALF_UP).toPlainString();
    }

    public static BigDecimal of(String amount) {
        return new BigDecimal(amount);
    }

    public static BigDecimal zeroIfNull(BigDecimal amount) {
        return amount == null ? BigDecimal.ZERO : amount;
    }

    /**
     * Same checks and messages as bankingbackend's MoneyRules. Returns the reason the amount is
     * refused, or null when it's fine, so callers throw the exception type they need.
     */
    public static String problemWith(BigDecimal amount) {
        if (amount == null) {
            return "Amount is required";
        }
        if (amount.signum() <= 0) {
            return "Amount must be greater than zero";
        }
        if (amount.stripTrailingZeros().scale() > MAX_SCALE) {
            return "Amount can have at most " + MAX_SCALE + " decimal places";
        }
        if (amount.compareTo(MAX_AMOUNT) > 0) {
            return "Amount is too large";
        }
        return null;
    }
}
