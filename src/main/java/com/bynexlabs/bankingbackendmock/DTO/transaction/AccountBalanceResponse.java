package com.bynexlabs.bankingbackendmock.DTO.transaction;

import com.bynexlabs.bankingbackendmock.constant.AccountStatus;
import com.bynexlabs.bankingbackendmock.constant.AccountType;

import java.math.BigDecimal;
import java.util.UUID;

/** An account's balances, e.g. for checking before a withdrawal. */
public record AccountBalanceResponse(String accountNumber, AccountType accountType, AccountStatus status,
                                     BigDecimal currentBalance, BigDecimal availableBalance,
                                     UUID memberId, String memberName) {
}
