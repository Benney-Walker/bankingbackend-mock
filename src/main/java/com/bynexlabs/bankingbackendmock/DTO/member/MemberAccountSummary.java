package com.bynexlabs.bankingbackendmock.DTO.member;

import com.bynexlabs.bankingbackendmock.enums.AccountStatus;
import com.bynexlabs.bankingbackendmock.enums.AccountType;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/** One of a member's accounts, without its balance. */
@Data
@AllArgsConstructor
@NoArgsConstructor
public class MemberAccountSummary {
    private String accountNumber;
    private AccountType accountType;
    private AccountStatus status;
}
