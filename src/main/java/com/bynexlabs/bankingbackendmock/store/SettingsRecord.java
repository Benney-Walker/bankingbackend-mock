package com.bynexlabs.bankingbackendmock.store;

import com.bynexlabs.bankingbackendmock.enums.WithdrawalFeeType;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;

/**
 * The financial settings, seeded with bankingbackend's mock values (V31, V32, V46). bankingbackend
 * has no endpoint for them yet, so neither does the mock.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class SettingsRecord {

    private BigDecimal initialShareAmount;
    private BigDecimal minFirstDeposit;
    private BigDecimal withdrawalMinBalance;
    private BigDecimal withdrawalDailyLimit;
    private boolean withdrawalFeeEnabled;
    private WithdrawalFeeType withdrawalFeeType;
    private BigDecimal withdrawalFeeValue;
    private int loanMinMembershipMonths;
}
