package com.bynexlabs.bankingbackendmock.DTO.location;

import com.bynexlabs.bankingbackendmock.enums.TransactionStatus;
import com.bynexlabs.bankingbackendmock.enums.TransactionType;

import java.math.BigDecimal;
import java.util.UUID;

/** The payment a PAYMENT location point was taken for. */
public record LocationPointPayment(UUID transactionId, TransactionType type, BigDecimal amount, TransactionStatus status,
                                   String memberName, String accountNumber) {
}
