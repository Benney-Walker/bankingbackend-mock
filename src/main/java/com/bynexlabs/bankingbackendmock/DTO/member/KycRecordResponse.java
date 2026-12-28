package com.bynexlabs.bankingbackendmock.DTO.member;

import com.bynexlabs.bankingbackendmock.constant.KycDocumentType;
import com.bynexlabs.bankingbackendmock.constant.KycStatus;
import com.bynexlabs.bankingbackendmock.constant.VerificationMethod;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;
import java.util.UUID;

/**
 * A KYC record as shown to reviewers. The document image itself is fetched separately
 * (GET /api/v1/members/{memberId}/kyc-document); its storage key is never exposed.
 */
@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class KycRecordResponse {

    private UUID memberId;
    private String firstName;
    private String lastName;
    private KycDocumentType documentType;
    private String idNumber;
    private KycStatus status;
    // Why the record was REJECTED (reviewer's reason); older records may hold the automated
    // check's note on why it went to MANUAL_REVIEW.
    private String reason;
    private VerificationMethod verificationMethod;
    private String reviewedByStaffId;
    private String registeredByStaffId;
    private LocalDateTime submittedAt;
    private LocalDateTime verifiedAt;
}
