package com.bynexlabs.bankingbackendmock.DTO.member;

import com.bynexlabs.bankingbackendmock.enums.MemberUpdateStatus;

import java.time.LocalDateTime;
import java.util.UUID;

/**
 * A proposed member update with the member's current values beside the proposed ones, so the
 * administrator can compare. {@code rejectionReason} is set once rejected.
 */
public record MemberUpdateProposalResponse(UUID requestId, UUID memberId, String memberName, String branchName,
                                           MemberUpdateStatus status,
                                           MemberUpdateValues current, MemberUpdateValues proposed,
                                           String requestedByStaffId, LocalDateTime requestedAt,
                                           String reviewedByStaffId, LocalDateTime reviewedAt,
                                           String rejectionReason) {
}
