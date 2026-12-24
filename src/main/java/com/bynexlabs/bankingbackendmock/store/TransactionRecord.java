package com.bynexlabs.bankingbackendmock.store;

import com.bynexlabs.bankingbackendmock.constant.TransactionChannel;
import com.bynexlabs.bankingbackendmock.constant.TransactionStatus;
import com.bynexlabs.bankingbackendmock.constant.TransactionType;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.UUID;

/**
 * A transaction held in memory. For a collector payment createdAt and updatedAt are the phone's
 * times and receivedAt is when the mock got it, as in bankingbackend since V45.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class TransactionRecord {

    private UUID id;
    private String idempotencyKey;
    private TransactionType type;
    private BigDecimal amount;
    /** Null for a collector handover, which moves cash between GL accounts only. */
    private String accountNumber;
    private String counterpartyAccountNumber;
    private BigDecimal feeAmount;
    private BigDecimal shareAmount;
    private TransactionStatus status;
    private String description;
    private String initiatedByStaffId;
    private TransactionChannel channel;
    private String failureReason;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
    private LocalDateTime receivedAt;
    private LocalDateTime postedAt;
    /** The daily submission a collector payment was handed in with; null until submitted. */
    private UUID submissionId;
    /** For a collector handover: the collector whose cash it was. */
    private String collectorStaffId;

    public boolean isCompleted() {
        return status == TransactionStatus.COMPLETED;
    }

    public boolean touches(String account) {
        return account.equals(accountNumber) || account.equals(counterpartyAccountNumber);
    }
}
