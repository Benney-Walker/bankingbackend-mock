package com.bynexlabs.bankingbackendmock.DTO.loan;

import com.bynexlabs.bankingbackendmock.enums.LoanFeeType;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;

public record LoanProductResponse(Integer id, String name, BigDecimal interestRatePercent, BigDecimal minAmount,
                                  BigDecimal maxAmount, Integer maxTermMonths, LoanFeeType processingFeeType,
                                  BigDecimal processingFeeValue, Integer guarantorsRequired, boolean active,
                                  LocalDateTime updatedAt, String updatedBy) {

    /** 0.1250 → 12.50 */
    public static BigDecimal percent(BigDecimal fraction) {
        return fraction.movePointRight(2).setScale(2, RoundingMode.HALF_UP);
    }
}
