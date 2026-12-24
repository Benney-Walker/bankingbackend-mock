package com.bynexlabs.bankingbackendmock.DTO.collector;

import com.bynexlabs.bankingbackendmock.constant.AccountType;

/** An account a collector can record against: number and type only. */
public record CollectorMemberAccount(String accountNumber, AccountType accountType) {
}
