package com.bynexlabs.bankingbackendmock.DTO.member;

import com.bynexlabs.bankingbackendmock.constant.MembershipStatus;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;
import java.util.UUID;

/**
 * One row in member search results (owner decisions 2026-11-23). Every row shows the member's
 * name, branch, membership status and accounts (number, type, status). {@code phoneNumber} is
 * filled for administrators and for agents searching their own branch; for a member of another
 * branch an agent gets null. Balances are never included.
 */
@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class MemberSummaryResponse {

    private UUID memberId;
    private String firstName;
    private String middleName;
    private String lastName;
    private String phoneNumber;
    private UUID branchId;
    private String branchName;
    private MembershipStatus membershipStatus;
    private List<MemberAccountSummary> accounts;
}
