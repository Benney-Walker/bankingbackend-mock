package com.bynexlabs.bankingbackendmock.store;

import com.bynexlabs.bankingbackendmock.constant.AccountStatus;
import com.bynexlabs.bankingbackendmock.constant.AccountType;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.UUID;

/** A member account held in memory. Current and available balance move together, as in bankingbackend. */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AccountRecord {

    private String accountNumber;
    private UUID memberId;
    private AccountType type;
    private AccountStatus status;
    private BigDecimal currentBalance;
    private BigDecimal availableBalance;
    private LocalDateTime createdAt;

    public void credit(BigDecimal amount) {
        currentBalance = currentBalance.add(amount);
        availableBalance = availableBalance.add(amount);
    }

    public void debit(BigDecimal amount) {
        currentBalance = currentBalance.subtract(amount);
        availableBalance = availableBalance.subtract(amount);
    }
}
