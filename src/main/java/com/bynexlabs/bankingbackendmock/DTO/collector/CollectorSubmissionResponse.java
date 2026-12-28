package com.bynexlabs.bankingbackendmock.DTO.collector;

import com.bynexlabs.bankingbackendmock.constant.CollectorSubmissionStatus;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

/**
 * A collector's daily submission. {@code expectedAmount} is the total of the completed payments
 * (the cash the collector should hand in); failed payments are counted separately. After
 * approval, {@code overageAmount} shows any cash counted above it; a shortage can't be approved
 * (owner decision 2026-11-23). {@code payments} is filled only when one submission is fetched.
 */
public record CollectorSubmissionResponse(UUID submissionId, String collectorStaffId, String collectorName,
                                          String branchName, CollectorSubmissionStatus status,
                                          LocalDateTime submittedAt, int paymentCount, BigDecimal expectedAmount,
                                          int failedCount, BigDecimal failedAmount, BigDecimal countedAmount,
                                          BigDecimal overageAmount,
                                          String approvedByStaffId, LocalDateTime approvedAt,
                                          List<CollectorPaymentResponse> payments) {
}
