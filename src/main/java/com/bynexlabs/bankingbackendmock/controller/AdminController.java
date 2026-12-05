package com.bynexlabs.bankingbackendmock.controller;

import com.bynexlabs.bankingbackendmock.DTO.common.PageResponse;
import com.bynexlabs.bankingbackendmock.DTO.member.KycRecordResponse;
import com.bynexlabs.bankingbackendmock.DTO.member.KycRejectionRequest;
import com.bynexlabs.bankingbackendmock.DTO.member.MemberProfileResponse;
import com.bynexlabs.bankingbackendmock.DTO.member.MemberUpdateProposalResponse;
import com.bynexlabs.bankingbackendmock.DTO.member.MemberUpdateRequest;
import com.bynexlabs.bankingbackendmock.enums.MemberUpdateStatus;
import com.bynexlabs.bankingbackendmock.enums.Roles;
import com.bynexlabs.bankingbackendmock.security.AuthenticatedStaffProvider;
import com.bynexlabs.bankingbackendmock.service.KycMockService;
import com.bynexlabs.bankingbackendmock.service.MemberMockService;
import com.bynexlabs.bankingbackendmock.service.MemberUpdateMockService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;
import java.util.UUID;

/** Administrator member and KYC work, as bankingbackend's AdminController (ADMINISTRATOR only). */
@RequiredArgsConstructor
@RestController
@RequestMapping("/api/admin")
public class AdminController {

    private static final Map<String, String> SUCCESS = Map.of("status", "success");

    private final MemberMockService memberService;
    private final MemberUpdateMockService memberUpdateService;
    private final KycMockService kycService;
    private final AuthenticatedStaffProvider staffProvider;

    @GetMapping("/v1/member-update-requests")
    public PageResponse<MemberUpdateProposalResponse> listMemberUpdates(
            @RequestParam(required = false) MemberUpdateStatus status,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return memberUpdateService.list(status, page, size);
    }

    @PostMapping("/v1/member-update-requests/{requestId}/approve")
    public MemberUpdateProposalResponse approveMemberUpdate(@PathVariable UUID requestId) {
        return memberUpdateService.approve(requestId, staffProvider.getStaff());
    }

    @PostMapping("/v1/member-update-requests/{requestId}/reject")
    public MemberUpdateProposalResponse rejectMemberUpdate(@PathVariable UUID requestId,
                                                           @Valid @RequestBody KycRejectionRequest request) {
        return memberUpdateService.reject(requestId, request.getReason(), staffProvider.getStaff());
    }

    @PutMapping("/v1/update-member/{memberId}")
    public MemberProfileResponse updateMember(@PathVariable UUID memberId,
                                              @Valid @RequestBody MemberUpdateRequest request) {
        return memberService.updateMemberContact(memberId, request, staffProvider.getStaffId());
    }

    @PostMapping("/v1/manual-kyc-approval/{memberId}")
    public ResponseEntity<Map<String, String>> approveKycInfo(@PathVariable UUID memberId) {
        kycService.approve(memberId, staffProvider.getStaff());
        return ResponseEntity.ok(SUCCESS);
    }

    @PostMapping("/v1/manual-kyc-rejection/{memberId}")
    public ResponseEntity<Map<String, String>> rejectKycInfo(@PathVariable UUID memberId,
                                                             @Valid @RequestBody KycRejectionRequest request) {
        kycService.reject(memberId, request.getReason(), staffProvider.getStaff());
        return ResponseEntity.ok(SUCCESS);
    }

    @GetMapping("/v1/kyc-reviews")
    public PageResponse<KycRecordResponse> listKycReviews(@RequestParam(required = false) String status,
                                                          @RequestParam(defaultValue = "0") int page,
                                                          @RequestParam(defaultValue = "20") int size) {
        return kycService.listForReview(status, page, size, staffProvider.getStaffId(),
                staffProvider.hasRole(Roles.ADMINISTRATOR));
    }

    @GetMapping("/v1/kyc-details/{memberId}")
    public KycRecordResponse getKycRecord(@PathVariable UUID memberId) {
        return kycService.getKycRecord(memberId, staffProvider.getStaffId(), staffProvider.hasRole(Roles.ADMINISTRATOR));
    }
}
