package com.bynexlabs.bankingbackendmock.service;

import com.bynexlabs.bankingbackendmock.DTO.common.PageResponse;
import com.bynexlabs.bankingbackendmock.DTO.member.KycRecordResponse;
import com.bynexlabs.bankingbackendmock.constant.AccountStatus;
import com.bynexlabs.bankingbackendmock.constant.AuditAction;
import com.bynexlabs.bankingbackendmock.constant.AuditTargetType;
import com.bynexlabs.bankingbackendmock.constant.ErrorCode;
import com.bynexlabs.bankingbackendmock.constant.KycDocumentType;
import com.bynexlabs.bankingbackendmock.constant.KycStatus;
import com.bynexlabs.bankingbackendmock.constant.MembershipStatus;
import com.bynexlabs.bankingbackendmock.constant.VerificationMethod;
import com.bynexlabs.bankingbackendmock.exception.BadRequestException;
import com.bynexlabs.bankingbackendmock.exception.ConflictException;
import com.bynexlabs.bankingbackendmock.exception.ForbiddenException;
import com.bynexlabs.bankingbackendmock.exception.PayloadTooLargeException;
import com.bynexlabs.bankingbackendmock.exception.ResourceNotFoundException;
import com.bynexlabs.bankingbackendmock.store.KycRecord;
import com.bynexlabs.bankingbackendmock.store.MemberRecord;
import com.bynexlabs.bankingbackendmock.store.MockDataStore;
import com.bynexlabs.bankingbackendmock.store.StaffRecord;
import com.bynexlabs.bankingbackendmock.util.Paging;
import com.bynexlabs.bankingbackendmock.util.PlaceholderImage;
import com.bynexlabs.bankingbackendmock.util.RequestChecks;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.Comparator;
import java.util.Locale;
import java.util.Objects;
import java.util.UUID;
import java.util.regex.Pattern;

/**
 * KYC with bankingbackend's upload rules (JPEG or PNG by content, 5 MB, one record per member,
 * re-upload only after a rejection and only by the registering staff member) and its manual
 * review. There is no OCR here: every upload goes to manual review, where a manager
 * approves it to activate the member and their accounts.
 */
@Service
@RequiredArgsConstructor
public class KycMockService {

    private static final long MAX_FILE_BYTES = 5L * 1024 * 1024;
    private static final int MAX_ID_NUMBER_LENGTH = 50;
    private static final Pattern GHANA_CARD_PIN = Pattern.compile("GHA-\\d{9}-\\d");
    private static final byte[] PNG_SIGNATURE = {(byte) 0x89, 'P', 'N', 'G'};
    private static final byte[] JPEG_SIGNATURE = {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF};
    private static final String NO_OCR_REASON = "Mock backend: no OCR runs here, so every document waits for manual review";

    private final MockDataStore store;
    private final ResponseMapper mapper;
    private final AuditMockService auditService;
    private final Clock clock;

    public KycRecordResponse submitKyc(UUID memberId, String documentType, String idNumber, MultipartFile file,
                                       StaffRecord uploader) {
        KycDocumentType type = parseDocumentType(documentType);
        String cleanIdNumber = requireValidIdNumber(type, idNumber);
        byte[] content = readFile(file);
        String contentType = detectImageType(content);
        return store.locked(() -> {
            MemberRecord member = store.findMember(memberId)
                    .orElseThrow(() -> new ResourceNotFoundException(ErrorCode.MEMBER_NOT_FOUND, "Member not found"));
            boolean idTaken = store.getKycRecords().values().stream()
                    .anyMatch(record -> !record.getMemberId().equals(memberId) && record.getIdNumber().equals(cleanIdNumber));
            if (idTaken) {
                throw new ConflictException(ErrorCode.ID_NUMBER_TAKEN, "This ID number is already registered to another member");
            }
            KycRecord existing = store.getKycRecords().get(memberId);
            boolean resubmission = existing != null;
            if (resubmission) {
                requireAllowedReupload(existing, member, uploader);
            }
            KycRecord saved = KycRecord.builder()
                    .memberId(memberId)
                    .documentType(type)
                    .idNumber(cleanIdNumber)
                    .status(KycStatus.MANUAL_REVIEW)
                    .reason(NO_OCR_REASON)
                    .verificationMethod(VerificationMethod.AUTOMATED)
                    .submittedAt(LocalDateTime.now(clock))
                    .documentContent(content)
                    .documentContentType(contentType)
                    .build();
            store.getKycRecords().put(memberId, saved);
            auditService.record(uploader.getStaffId(), resubmission ? AuditAction.KYC_RESUBMITTED : AuditAction.KYC_SUBMITTED,
                    AuditTargetType.MEMBER, memberId, type.name());
            return mapper.kyc(saved);
        });
    }

    /** Activates the member and their accounts. */
    public KycRecordResponse approve(UUID memberId, StaffRecord admin) {
        return store.locked(() -> {
            MemberRecord member = store.findMember(memberId)
                    .orElseThrow(() -> new ResourceNotFoundException(ErrorCode.MEMBER_NOT_FOUND, "Could not find membership record to update"));
            KycRecord record = reviewableRecord(memberId);
            LocalDateTime now = LocalDateTime.now(clock);
            record.setStatus(KycStatus.VERIFIED);
            record.setReason(null);
            record.setVerificationMethod(VerificationMethod.MANUAL);
            record.setReviewedByStaffId(admin.getStaffId());
            record.setVerifiedAt(now);
            member.setStatus(MembershipStatus.ACTIVE);
            member.setUpdatedAt(now);
            store.accountsOf(memberId).forEach(account -> account.setStatus(AccountStatus.ACTIVE));
            auditService.record(admin.getStaffId(), AuditAction.KYC_APPROVED, AuditTargetType.MEMBER, memberId,
                    "Member and accounts activated");
            return mapper.kyc(record);
        });
    }

    /** The member stays PENDING; the registering staff member can upload a clearer document. */
    public KycRecordResponse reject(UUID memberId, String reason, StaffRecord admin) {
        if (reason == null || reason.isBlank()) {
            throw new BadRequestException(ErrorCode.REJECTION_REASON_REQUIRED, "A rejection reason is required");
        }
        return store.locked(() -> {
            store.findMember(memberId)
                    .orElseThrow(() -> new ResourceNotFoundException(ErrorCode.MEMBER_NOT_FOUND, "Could not find membership record to update"));
            KycRecord record = reviewableRecord(memberId);
            record.setStatus(KycStatus.REJECTED);
            record.setReason(reason);
            record.setVerificationMethod(VerificationMethod.MANUAL);
            record.setReviewedByStaffId(admin.getStaffId());
            auditService.record(admin.getStaffId(), AuditAction.KYC_REJECTED, AuditTargetType.MEMBER, memberId,
                    "Reason: " + reason);
            return mapper.kyc(record);
        });
    }

    /** Oldest first; status defaults to MANUAL_REVIEW. */
    public PageResponse<KycRecordResponse> listForReview(String status, int page, int size, String viewerStaffId,
                                                         boolean viewerIsAdmin) {
        KycStatus kycStatus = parseStatus(status);
        RequestChecks.requireValidPage(page, size);
        return store.locked(() -> Paging.page(store.getKycRecords().values().stream()
                .filter(record -> record.getStatus() == kycStatus)
                .filter(record -> viewerIsAdmin || viewerStaffId.equals(registeredBy(record)))
                .sorted(Comparator.comparing(KycRecord::getSubmittedAt))
                .map(mapper::kyc)
                .toList(), page, size));
    }

    public KycRecordResponse getKycRecord(UUID memberId, String viewerStaffId, boolean viewerIsAdmin) {
        return store.locked(() -> mapper.kyc(visibleRecord(memberId, viewerStaffId, viewerIsAdmin)));
    }

    /** The uploaded image, or a drawn placeholder for seeded records. Each view is audited. */
    public KycDocument document(UUID memberId, String viewerStaffId, boolean viewerIsAdmin) {
        return store.locked(() -> {
            KycRecord record = visibleRecord(memberId, viewerStaffId, viewerIsAdmin);
            auditService.record(viewerStaffId, AuditAction.KYC_DOCUMENT_VIEWED, AuditTargetType.MEMBER, memberId, null);
            if (record.getDocumentContent() != null) {
                return new KycDocument(record.getDocumentContent(), record.getDocumentContentType());
            }
            MemberRecord member = store.getMembers().get(memberId);
            byte[] placeholder = PlaceholderImage.idCardPng(member.fullName(), record.getDocumentType().name(),
                    record.getIdNumber());
            return new KycDocument(placeholder, MediaType.IMAGE_PNG_VALUE);
        });
    }

    private KycRecord visibleRecord(UUID memberId, String viewerStaffId, boolean viewerIsAdmin) {
        KycRecord record = store.getKycRecords().get(memberId);
        if (record == null) {
            throw new ResourceNotFoundException(ErrorCode.KYC_RECORD_NOT_FOUND, "No KYC record for this member");
        }
        if (!viewerIsAdmin && !Objects.equals(viewerStaffId, registeredBy(record))) {
            throw new ForbiddenException(ErrorCode.KYC_RECORD_NOT_YOURS, "You can only view KYC records of members you registered");
        }
        return record;
    }

    private KycRecord reviewableRecord(UUID memberId) {
        KycRecord record = store.getKycRecords().get(memberId);
        if (record == null) {
            throw new ConflictException(ErrorCode.KYC_NOT_SUBMITTED, "This member has not submitted a KYC document yet");
        }
        if (record.getStatus() != KycStatus.PENDING && record.getStatus() != KycStatus.MANUAL_REVIEW) {
            throw new ConflictException(ErrorCode.KYC_NOT_REVIEWABLE, "This member's KYC is " + record.getStatus() + " and can't be reviewed");
        }
        return record;
    }

    private static void requireAllowedReupload(KycRecord existing, MemberRecord member, StaffRecord uploader) {
        if (existing.getStatus() != KycStatus.REJECTED) {
            throw new ConflictException(ErrorCode.KYC_ALREADY_SUBMITTED, "A KYC document has already been submitted for this member");
        }
        if (!uploader.getStaffId().equals(member.getRegisteredByStaffId())) {
            throw new ForbiddenException(ErrorCode.KYC_REUPLOAD_NOT_ALLOWED, "Only the staff member who registered this member can re-upload their KYC document");
        }
    }

    private String registeredBy(KycRecord record) {
        return store.getMembers().get(record.getMemberId()).getRegisteredByStaffId();
    }

    private static KycStatus parseStatus(String status) {
        if (status == null || status.isBlank()) {
            return KycStatus.MANUAL_REVIEW;
        }
        try {
            return KycStatus.valueOf(status.trim().toUpperCase(Locale.ENGLISH));
        } catch (IllegalArgumentException e) {
            throw new BadRequestException(ErrorCode.INVALID_KYC_STATUS, "status must be one of " + Arrays.toString(KycStatus.values()));
        }
    }

    private static KycDocumentType parseDocumentType(String documentType) {
        try {
            return KycDocumentType.valueOf(documentType.trim().toUpperCase(Locale.ENGLISH));
        } catch (IllegalArgumentException | NullPointerException e) {
            throw new BadRequestException(ErrorCode.INVALID_DOCUMENT_TYPE, "Document type must be one of " + Arrays.toString(KycDocumentType.values()));
        }
    }

    private static String requireValidIdNumber(KycDocumentType type, String idNumber) {
        if (idNumber == null || idNumber.isBlank()) {
            throw new BadRequestException(ErrorCode.ID_NUMBER_REQUIRED, "ID number is required");
        }
        String clean = idNumber.trim();
        if (clean.length() > MAX_ID_NUMBER_LENGTH) {
            throw new BadRequestException(ErrorCode.ID_NUMBER_TOO_LONG, "ID number must be at most 50 characters");
        }
        if (type == KycDocumentType.ECOWAS_CARD && !GHANA_CARD_PIN.matcher(clean).matches()) {
            throw new BadRequestException(ErrorCode.INVALID_GHANA_CARD_NUMBER, "Ghana Card number must look like GHA-123456789-0");
        }
        return clean;
    }

    private static byte[] readFile(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new BadRequestException(ErrorCode.KYC_DOCUMENT_EMPTY, "The KYC document file is empty");
        }
        if (file.getSize() > MAX_FILE_BYTES) {
            throw new PayloadTooLargeException(ErrorCode.KYC_DOCUMENT_TOO_LARGE, "The KYC document must be 5 MB or smaller");
        }
        try {
            return file.getBytes();
        } catch (IOException e) {
            throw new UncheckedIOException("Could not read the uploaded KYC document", e);
        }
    }

    // Decided by the file's first bytes, not its name or declared type, as bankingbackend does.
    private static String detectImageType(byte[] content) {
        if (startsWith(content, PNG_SIGNATURE)) {
            return MediaType.IMAGE_PNG_VALUE;
        }
        if (startsWith(content, JPEG_SIGNATURE)) {
            return MediaType.IMAGE_JPEG_VALUE;
        }
        throw new BadRequestException(ErrorCode.KYC_DOCUMENT_WRONG_TYPE, "The KYC document must be a JPEG or PNG image");
    }

    private static boolean startsWith(byte[] content, byte[] signature) {
        return content.length >= signature.length
                && Arrays.equals(Arrays.copyOf(content, signature.length), signature);
    }
}
