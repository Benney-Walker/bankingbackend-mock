package com.bynexlabs.bankingbackendmock.store;

import com.bynexlabs.bankingbackendmock.constant.CollectorSubmissionStatus;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.UUID;

/** A collector's daily submission held in memory. */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class SubmissionRecord {

    private UUID id;
    private String collectorStaffId;
    private UUID branchId;
    private CollectorSubmissionStatus status;
    private LocalDateTime submittedAt;
    private int paymentCount;
    private BigDecimal expectedAmount;
    private int failedCount;
    private BigDecimal failedAmount;
    private BigDecimal countedAmount;
    private BigDecimal overageAmount;
    private String approvedByStaffId;
    private LocalDateTime approvedAt;
}
