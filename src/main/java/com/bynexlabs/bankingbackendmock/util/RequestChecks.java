package com.bynexlabs.bankingbackendmock.util;

import com.bynexlabs.bankingbackendmock.constant.ErrorCode;
import com.bynexlabs.bankingbackendmock.exception.BadRequestException;

import java.math.BigDecimal;

/** Request checks several services share, with bankingbackend's 400 messages. */
public final class RequestChecks {

    private static final int MAX_KEY_LENGTH = 100;
    private static final BigDecimal MAX_AMOUNT = new BigDecimal("999999999999999.9999");

    private RequestChecks() {
    }

    /** Same checks, messages and codes as bankingbackend's MoneyRules. */
    public static BigDecimal requireValidAmount(BigDecimal amount) {
        if (amount == null) {
            throw new BadRequestException(ErrorCode.AMOUNT_REQUIRED, "Amount is required");
        }
        if (amount.signum() <= 0) {
            throw new BadRequestException(ErrorCode.AMOUNT_NOT_POSITIVE, "Amount must be greater than zero");
        }
        if (amount.stripTrailingZeros().scale() > Money.MAX_SCALE) {
            throw new BadRequestException(ErrorCode.AMOUNT_TOO_MANY_DECIMALS,
                    "Amount can have at most " + Money.MAX_SCALE + " decimal places");
        }
        if (amount.compareTo(MAX_AMOUNT) > 0) {
            throw new BadRequestException(ErrorCode.AMOUNT_TOO_LARGE, "Amount is too large");
        }
        return amount;
    }

    public static String requireValidKey(String key) {
        if (key == null || key.isBlank()) {
            throw new BadRequestException(ErrorCode.IDEMPOTENCY_KEY_REQUIRED, "Idempotency key is required");
        }
        if (key.trim().length() > MAX_KEY_LENGTH) {
            throw new BadRequestException(ErrorCode.IDEMPOTENCY_KEY_TOO_LONG, "Idempotency key must be at most " + MAX_KEY_LENGTH + " characters");
        }
        return key.trim();
    }

    /**
     * For requests where the key may be left out (member registration, loan applications): null
     * when none was sent, otherwise the key checked as above.
     */
    public static String optionalKey(String key) {
        return key == null || key.isBlank() ? null : requireValidKey(key);
    }

    public static void requireValidPage(int page, int size) {
        if (page < 0 || size < 1 || size > Paging.MAX_PAGE_SIZE) {
            throw new BadRequestException(ErrorCode.PAGE_OUT_OF_RANGE,
                    "page must be 0 or more and size between 1 and " + Paging.MAX_PAGE_SIZE);
        }
    }
}
