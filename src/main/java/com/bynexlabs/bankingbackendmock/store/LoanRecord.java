package com.bynexlabs.bankingbackendmock.store;

import com.bynexlabs.bankingbackendmock.constant.LoanAccountStatus;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** A disbursed loan with its monthly installments, held in memory. */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class LoanRecord {

    private UUID id;
    private UUID applicationId;
    private UUID memberId;
    private String accountNumber;
    private String productName;
    private BigDecimal amount;
    private BigDecimal interestRatePercent;
    private BigDecimal totalInterest;
    private BigDecimal processingFee;
    private Integer termMonths;
    private LocalDate disbursementDate;
    private LocalDate maturityDate;
    private LoanAccountStatus status;
    private LocalDateTime createdAt;
    @Builder.Default
    private List<InstallmentRecord> installments = new ArrayList<>();
}
