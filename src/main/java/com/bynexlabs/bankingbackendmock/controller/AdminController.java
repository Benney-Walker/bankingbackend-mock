package com.bynexlabs.bankingbackendmock.controller;

import com.bynexlabs.bankingbackendmock.DTO.audit.AuditLogEntryResponse;
import com.bynexlabs.bankingbackendmock.DTO.common.PageResponse;
import com.bynexlabs.bankingbackendmock.DTO.ledger.TrialBalanceResponse;
import com.bynexlabs.bankingbackendmock.DTO.member.KycRecordResponse;
import com.bynexlabs.bankingbackendmock.DTO.member.KycStatusRequest;
import com.bynexlabs.bankingbackendmock.DTO.member.MemberProfileResponse;
import com.bynexlabs.bankingbackendmock.DTO.member.MemberUpdateProposalResponse;
import com.bynexlabs.bankingbackendmock.DTO.member.MemberUpdateRequest;
import com.bynexlabs.bankingbackendmock.DTO.member.MemberUpdateStatusRequest;
import com.bynexlabs.bankingbackendmock.constant.ApplicationStatus;
import com.bynexlabs.bankingbackendmock.constant.AuditAction;
import com.bynexlabs.bankingbackendmock.constant.AuditTargetType;
import com.bynexlabs.bankingbackendmock.constant.KycStatus;
import com.bynexlabs.bankingbackendmock.constant.Roles;
import com.bynexlabs.bankingbackendmock.security.AuthenticatedStaffProvider;
import com.bynexlabs.bankingbackendmock.service.AuditMockService;
import com.bynexlabs.bankingbackendmock.service.KycMockService;
import com.bynexlabs.bankingbackendmock.service.LedgerMockService;
import com.bynexlabs.bankingbackendmock.service.MemberMockService;
import com.bynexlabs.bankingbackendmock.service.MemberUpdateMockService;
import com.bynexlabs.bankingbackendmock.store.StaffRecord;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;
import java.util.UUID;

/** Manager-only endpoints (the URL rules in SecurityConfig), as bankingbackend's AdminController. */
@RequiredArgsConstructor
@RestController
@RequestMapping("/api/v1")
public class AdminController {

    private final MemberMockService memberService;
    private final MemberUpdateMockService memberUpdateService;
    private final KycMockService kycService;
    private final AuditMockService auditService;
    private final LedgerMockService ledgerService;
    private final AuthenticatedStaffProvider staffProvider;

    /** Proposed member updates by status (default PENDING), newest first. */
    @GetMapping("/member-update-requests")
    public PageResponse<MemberUpdateProposalResponse> listMemberUpdates(
            @RequestParam(required = false) ApplicationStatus status,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return memberUpdateService.list(status, page, size);
    }

    @GetMapping("/member-update-requests/{requestId}")
    public MemberUpdateProposalResponse getMemberUpdate(@PathVariable UUID requestId) {
        return memberUpdateService.get(requestId);
    }

    /** APPROVED applies the change; REJECTED needs a reason (400 REJECTION_REASON_REQUIRED). */
    @PatchMapping("/member-update-requests/{requestId}/status")
    public MemberUpdateProposalResponse reviewMemberUpdate(@PathVariable UUID requestId,
                                                           @Valid @RequestBody MemberUpdateStatusRequest request) {
        StaffRecord manager = staffProvider.getStaff();
        if (ApplicationStatus.valueOf(request.getStatus()) == ApplicationStatus.REJECTED) {
            return memberUpdateService.reject(requestId, request.getReason(), manager);
        }
        return memberUpdateService.approve(requestId, manager);
    }

    @PutMapping("/members/{memberId}")
    public MemberProfileResponse updateMember(@PathVariable UUID memberId,
                                              @Valid @RequestBody MemberUpdateRequest request) {
        return memberService.updateMemberContact(memberId, request, staffProvider.getStaffId());
    }

    /** Manual KYC review: VERIFIED activates the member and accounts; REJECTED needs a reason. */
    @PatchMapping("/members/{memberId}/kyc/status")
    public KycRecordResponse reviewKyc(@PathVariable UUID memberId, @Valid @RequestBody KycStatusRequest request) {
        StaffRecord manager = staffProvider.getStaff();
        if (KycStatus.valueOf(request.getStatus()) == KycStatus.REJECTED) {
            return kycService.reject(memberId, request.getReason(), manager);
        }
        return kycService.approve(memberId, manager);
    }

    @GetMapping("/kyc-reviews")
    public PageResponse<KycRecordResponse> listKycReviews(@RequestParam(required = false) String status,
                                                          @RequestParam(defaultValue = "0") int page,
                                                          @RequestParam(defaultValue = "20") int size) {
        return kycService.listForReview(status, page, size, staffProvider.getStaffId(),
                staffProvider.hasRole(Roles.MANAGER));
    }

    @GetMapping("/members/{memberId}/kyc")
    public KycRecordResponse getKycRecord(@PathVariable UUID memberId) {
        return kycService.getKycRecord(memberId, staffProvider.getStaffId(), staffProvider.hasRole(Roles.MANAGER));
    }

    /** Newest first; every filter optional; from and to are instants, to exclusive. */
    @GetMapping("/audit-log-entries")
    public PageResponse<AuditLogEntryResponse> auditLog(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant to,
            @RequestParam(required = false) String actorStaffId,
            @RequestParam(required = false) AuditAction action,
            @RequestParam(required = false) AuditTargetType targetType,
            @RequestParam(required = false) String targetId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return auditService.search(from, to, actorStaffId, action, targetType, targetId, page, size);
    }

    @GetMapping("/ledger/trial-balance")
    public TrialBalanceResponse trialBalance() {
        return ledgerService.trialBalance();
    }
}
