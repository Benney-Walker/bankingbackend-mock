package com.bynexlabs.bankingbackendmock.util;

import java.math.BigDecimal;
import java.math.RoundingMode;

/** Money helpers shared by the services, matching bankingbackend's wording and rounding. */
public final class Money {

    public static final int MAX_SCALE = 4;
    private static final int DISPLAY_SCALE = 2;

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

}
