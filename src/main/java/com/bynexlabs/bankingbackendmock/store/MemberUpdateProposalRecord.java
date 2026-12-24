package com.bynexlabs.bankingbackendmock.store;

import com.bynexlabs.bankingbackendmock.constant.ApplicationStatus;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;
import java.util.UUID;

/** A proposed change to a member's phone, address and occupation, held in memory. */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class MemberUpdateProposalRecord {

    private UUID id;
    private UUID memberId;
    private ApplicationStatus status;
    private String phoneNumber;
    private String residentialAddress;
    private String occupation;
    private String requestedByStaffId;
    private LocalDateTime requestedAt;
    private String reviewedByStaffId;
    private LocalDateTime reviewedAt;
    private String rejectionReason;
}
