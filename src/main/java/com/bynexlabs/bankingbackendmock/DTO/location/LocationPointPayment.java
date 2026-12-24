package com.bynexlabs.bankingbackendmock.DTO.location;

import com.bynexlabs.bankingbackendmock.constant.TransactionStatus;
import com.bynexlabs.bankingbackendmock.constant.TransactionType;

import java.math.BigDecimal;
import java.util.UUID;

/** The payment a PAYMENT location point was taken for. */
public record LocationPointPayment(UUID transactionId, TransactionType type, BigDecimal amount, TransactionStatus status,
                                   String memberName, String accountNumber) {
}
