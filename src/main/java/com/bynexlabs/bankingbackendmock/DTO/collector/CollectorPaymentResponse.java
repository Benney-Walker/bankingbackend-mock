package com.bynexlabs.bankingbackendmock.DTO.collector;

import com.bynexlabs.bankingbackendmock.constant.CollectorPaymentType;
import com.bynexlabs.bankingbackendmock.constant.TransactionStatus;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.UUID;

/**
 * A collector payment. Applied on arrival: COMPLETED (balance updated, member texted), or FAILED
 * with failureReason if it couldn't be applied. createdAt and updatedAt are the phone's times;
 * receivedAt is when the backend got it.
 */
public record CollectorPaymentResponse(UUID transactionId, String idempotencyKey, CollectorPaymentType type,
                                       String accountNumber, String memberName, BigDecimal amount,
                                       TransactionStatus status, String failureReason, LocalDateTime createdAt,
                                       LocalDateTime updatedAt, LocalDateTime receivedAt,
                                       LocalDateTime postedAt) {
}
