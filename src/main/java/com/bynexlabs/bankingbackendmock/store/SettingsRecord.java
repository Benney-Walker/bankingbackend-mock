package com.bynexlabs.bankingbackendmock.store;

import com.bynexlabs.bankingbackendmock.constant.FeeType;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.Instant;

/**
 * The financial settings (bankingbackend's FinancialSettings). bankingbackend starts them empty
 * (V54) and refuses most changes until a manager saves them; the mock's seed has history that was
 * made under them, so it starts with them saved, at bankingbackend's earlier values (V31, V32, V46).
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
    /** Null until the settings are first saved. */
    private Boolean withdrawalFeeEnabled;
    /** Null until the settings are first saved. */
    private FeeType withdrawalFeeType;
    private BigDecimal withdrawalFeeValue;
    private int loanMinMembershipMonths;
    private long version;
    private Instant updatedAt;
    private String updatedBy;
    /** True once a manager has saved the settings. */
    private boolean configured;

    /** Whether withdrawals carry a fee; false while the settings are unset. */
    public boolean chargesWithdrawalFee() {
        return Boolean.TRUE.equals(withdrawalFeeEnabled);
    }
}
