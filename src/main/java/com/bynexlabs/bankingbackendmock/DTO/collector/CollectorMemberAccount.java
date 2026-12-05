package com.bynexlabs.bankingbackendmock.DTO.collector;

import com.bynexlabs.bankingbackendmock.enums.AccountType;

/** An account a collector can record against: number and type only. */
public record CollectorMemberAccount(String accountNumber, AccountType accountType) {
}
