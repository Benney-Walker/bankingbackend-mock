package com.bynexlabs.bankingbackendmock.util;

import com.bynexlabs.bankingbackendmock.exception.BadRequestException;

import java.math.BigDecimal;

/** Request checks several services share, with bankingbackend's 400 messages. */
public final class RequestChecks {

    private static final int MAX_KEY_LENGTH = 100;

    private RequestChecks() {
    }

    public static BigDecimal requireValidAmount(BigDecimal amount) {
        String problem = Money.problemWith(amount);
        if (problem != null) {
            throw new BadRequestException(problem);
        }
        return amount;
    }

    public static String requireValidKey(String key) {
        if (key == null || key.isBlank()) {
            throw new BadRequestException("Idempotency key is required");
        }
        if (key.trim().length() > MAX_KEY_LENGTH) {
            throw new BadRequestException("Idempotency key must be at most " + MAX_KEY_LENGTH + " characters");
        }
        return key.trim();
    }

    public static void requireValidPage(int page, int size) {
        String problem = Paging.problemWith(page, size);
        if (problem != null) {
            throw new BadRequestException(problem);
        }
    }
}
