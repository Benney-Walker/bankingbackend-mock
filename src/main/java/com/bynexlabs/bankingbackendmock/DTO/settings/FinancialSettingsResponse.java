package com.bynexlabs.bankingbackendmock.DTO.settings;

import com.bynexlabs.bankingbackendmock.enums.WithdrawalFeeType;

import java.math.BigDecimal;
import java.time.Instant;

/**
 * The current financial settings. A client that edits them sends version back in its update,
 * so an edit made from an out-of-date copy is rejected instead of silently overwriting.
 */
public record FinancialSettingsResponse(
        BigDecimal initialShareAmount,
        BigDecimal minFirstDeposit,
        BigDecimal withdrawalMinBalance,
        BigDecimal withdrawalDailyLimit,
        boolean withdrawalFeeEnabled,
        WithdrawalFeeType withdrawalFeeType,
        BigDecimal withdrawalFeeValue,
        int loanMinMembershipMonths,
        long version,
        Instant updatedAt,
        String updatedBy) {
}
