package com.bynexlabs.bankingbackendmock.store;

import com.bynexlabs.bankingbackendmock.constant.ApplicationStatus;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** A loan application held in memory. */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class LoanApplicationRecord {

    private UUID id;
    private UUID memberId;
    private Integer productId;
    private BigDecimal requestedAmount;
    private Integer termMonths;
    private BigDecimal approvedAmount;
    private String purpose;
    private ApplicationStatus status;
    private String rejectionReason;
    private String appliedByStaffId;
    /** The optional key the application was sent with (bankingbackend V53). */
    private String idempotencyKey;
    private String reviewedByStaffId;
    private LocalDateTime createdAt;
    private LocalDateTime reviewedAt;
    @Builder.Default
    private List<UUID> guarantorMemberIds = new ArrayList<>();
    private UUID loanId;
}
