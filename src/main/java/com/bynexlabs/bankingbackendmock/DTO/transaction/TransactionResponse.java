package com.bynexlabs.bankingbackendmock.DTO.transaction;

import com.bynexlabs.bankingbackendmock.constant.TransactionStatus;
import com.bynexlabs.bankingbackendmock.constant.TransactionType;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.UUID;

/** A recorded transaction as returned to the apps. Recorded transactions are final (D16). */
@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class TransactionResponse {

    private UUID transactionId;
    private String idempotencyKey;
    private TransactionType transactionType;
    private BigDecimal amount;
    private String accountNumber;

    /** A transfer's destination, or the shares account that received a first deposit's share part. */
    private String counterpartyAccountNumber;

    /** Withdrawal fee, taken on top of amount. */
    private BigDecimal feeAmount;

    /** Share part of a first deposit; amount minus this went to accountNumber. */
    private BigDecimal shareAmount;
    private TransactionStatus status;
    private String description;
    private String initiatedByStaffId;
    private LocalDateTime createdAt;
    private LocalDateTime postedAt;
}
