package com.bynexlabs.bankingbackendmock.controller;

import com.bynexlabs.bankingbackendmock.DTO.CreationResult;
import com.bynexlabs.bankingbackendmock.DTO.common.PageResponse;
import com.bynexlabs.bankingbackendmock.DTO.member.KycRecordResponse;
import com.bynexlabs.bankingbackendmock.DTO.member.MemberDetails;
import com.bynexlabs.bankingbackendmock.DTO.member.MemberProfileResponse;
import com.bynexlabs.bankingbackendmock.DTO.member.MemberSummaryResponse;
import com.bynexlabs.bankingbackendmock.DTO.member.MemberUpdateProposalResponse;
import com.bynexlabs.bankingbackendmock.DTO.member.MemberUpdateRequest;
import com.bynexlabs.bankingbackendmock.constant.MembershipStatus;
import com.bynexlabs.bankingbackendmock.constant.Roles;
import com.bynexlabs.bankingbackendmock.security.AuthenticatedStaffProvider;
import com.bynexlabs.bankingbackendmock.service.KycDocument;
import com.bynexlabs.bankingbackendmock.service.KycMockService;
import com.bynexlabs.bankingbackendmock.service.MemberMockService;
import com.bynexlabs.bankingbackendmock.service.MemberUpdateMockService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.util.UUID;

@RequiredArgsConstructor
@RestController
@RequestMapping("/api/v1")
public class MemberController {

    private final MemberMockService memberService;
    private final MemberUpdateMockService memberUpdateService;
    private final KycMockService kycService;
    private final AuthenticatedStaffProvider staffProvider;

    /** Any branch, by part of a name or phone, or an exact account number; agents don't see another branch's phone. */
    @GetMapping("/members/search")
    public PageResponse<MemberSummaryResponse> searchMembers(@RequestParam(required = false) String query,
                                                             @RequestParam(defaultValue = "0") int page,
                                                             @RequestParam(defaultValue = "20") int size) {
        return memberService.searchMembers(query, page, size, staffProvider.getStaff(),
                staffProvider.hasRole(Roles.MANAGER));
    }

    @GetMapping("/members")
    public PageResponse<MemberSummaryResponse> listMembers(@RequestParam(required = false) MembershipStatus status,
                                                           @RequestParam(required = false) UUID branchId,
                                                           @RequestParam(defaultValue = "0") int page,
                                                           @RequestParam(defaultValue = "20") int size) {
        return memberService.listMembers(status, branchId, page, size, staffProvider.getStaff(),
                staffProvider.hasRole(Roles.MANAGER));
    }

    @PostMapping("/members/{memberId}/update-requests")
    public ResponseEntity<MemberUpdateProposalResponse> proposeMemberUpdate(@PathVariable UUID memberId,
                                                                            @Valid @RequestBody MemberUpdateRequest request) {
        MemberUpdateProposalResponse proposal = memberUpdateService.propose(memberId, request, staffProvider.getStaff());
        return CreationResult.created(proposal)
                .toResponse("/api/v1/member-update-requests/{requestId}", proposal.requestId());
    }

    @GetMapping("/staff/me/member-update-requests")
    public PageResponse<MemberUpdateProposalResponse> myMemberUpdates(@RequestParam(defaultValue = "0") int page,
                                                                     @RequestParam(defaultValue = "20") int size) {
        return memberUpdateService.mine(staffProvider.getStaff(), page, size);
    }

    @GetMapping("/members/{memberId}")
    public MemberProfileResponse getMember(@PathVariable UUID memberId) {
        return memberService.getMemberProfile(memberId);
    }

    /** 201 with the new member, whose accounts list is empty, as in bankingbackend. */
    @PostMapping("/members")
    public ResponseEntity<MemberProfileResponse> addNewMember(@Valid @RequestBody MemberDetails memberDetails) {
        MemberProfileResponse member = memberService.registerNewMember(memberDetails, staffProvider.getStaff());
        return CreationResult.created(member).toResponse("/api/v1/members/{memberId}", member.getMemberId());
    }

    /** 201 with the KYC record; its Location is the document image, as in bankingbackend. */
    @PostMapping(value = "/members/{memberId}/kyc-document", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<KycRecordResponse> submitKyc(@PathVariable UUID memberId,
                                                       @RequestParam("documentType") String documentType,
                                                       @RequestParam("idNumber") String idNumber,
                                                       @RequestParam("file") MultipartFile file) {
        KycRecordResponse kyc = kycService.submitKyc(memberId, documentType, idNumber, file, staffProvider.getStaff());
        return CreationResult.created(kyc).toResponse("/api/v1/members/{memberId}/kyc-document", memberId);
    }

    @GetMapping("/members/{memberId}/kyc-document")
    public ResponseEntity<byte[]> getKycDocument(@PathVariable UUID memberId) {
        KycDocument document = kycService.document(memberId, staffProvider.getStaffId(),
                staffProvider.hasRole(Roles.MANAGER));
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(document.contentType()))
                .header(HttpHeaders.CONTENT_DISPOSITION, "inline")
                // Identity documents must not be kept in browser or proxy caches.
                .cacheControl(CacheControl.noStore())
                .body(document.content());
    }
}
