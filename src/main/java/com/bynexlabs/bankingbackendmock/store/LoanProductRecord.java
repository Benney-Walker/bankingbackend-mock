package com.bynexlabs.bankingbackendmock.store;

import com.bynexlabs.bankingbackendmock.enums.LoanFeeType;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/** A loan product held in memory. The rate is kept in percent (12.50), as the API shows it. */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class LoanProductRecord {

    private Integer id;
    private String name;
    private BigDecimal interestRatePercent;
    private BigDecimal minAmount;
    private BigDecimal maxAmount;
    private Integer maxTermMonths;
    private LoanFeeType processingFeeType;
    private BigDecimal processingFeeValue;
    private Integer guarantorsRequired;
    private boolean active;
    private LocalDateTime updatedAt;
    private String updatedBy;
}
