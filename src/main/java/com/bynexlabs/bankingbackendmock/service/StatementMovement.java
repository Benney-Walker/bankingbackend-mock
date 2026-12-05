package com.bynexlabs.bankingbackendmock.service;

import java.math.BigDecimal;

/** One line a transaction puts on an account statement: money in is positive, money out negative. */
public record StatementMovement(String details, BigDecimal amount) {
}
