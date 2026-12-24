package com.bynexlabs.bankingbackendmock.store;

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
 * A member's KYC record. An uploaded file is kept in memory as sent; seeded records have none and
 * get a drawn placeholder when viewed.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class KycRecord {

    private UUID memberId;
    private KycDocumentType documentType;
    private String idNumber;
    private KycStatus status;
    private String reason;
    private VerificationMethod verificationMethod;
    private String reviewedByStaffId;
    private LocalDateTime submittedAt;
    private LocalDateTime verifiedAt;
    private byte[] documentContent;
    private String documentContentType;
}
