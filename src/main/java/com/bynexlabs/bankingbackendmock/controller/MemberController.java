package com.bynexlabs.bankingbackendmock.controller;

import com.bynexlabs.bankingbackendmock.DTO.common.PageResponse;
import com.bynexlabs.bankingbackendmock.DTO.member.MemberDetails;
import com.bynexlabs.bankingbackendmock.DTO.member.MemberProfileResponse;
import com.bynexlabs.bankingbackendmock.DTO.member.MemberSummaryResponse;
import com.bynexlabs.bankingbackendmock.DTO.member.MemberUpdateProposalResponse;
import com.bynexlabs.bankingbackendmock.DTO.member.MemberUpdateRequest;
import com.bynexlabs.bankingbackendmock.enums.MembershipStatus;
import com.bynexlabs.bankingbackendmock.enums.Roles;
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

import java.util.Map;
import java.util.UUID;

/** Members for administrators and agents, as bankingbackend's MemberController. */
@RequiredArgsConstructor
@RestController
@RequestMapping("/api/member")
public class MemberController {

    private final MemberMockService memberService;
    private final MemberUpdateMockService memberUpdateService;
    private final KycMockService kycService;
    private final AuthenticatedStaffProvider staffProvider;

    @GetMapping("/v1/search-members")
    public PageResponse<MemberSummaryResponse> searchMembers(@RequestParam(required = false) String query,
                                                             @RequestParam(defaultValue = "0") int page,
                                                             @RequestParam(defaultValue = "20") int size) {
        return memberService.searchMembers(query, page, size, staffProvider.getStaff(),
                staffProvider.hasRole(Roles.ADMINISTRATOR));
    }

    @GetMapping("/v1/members")
    public PageResponse<MemberSummaryResponse> listMembers(@RequestParam(required = false) MembershipStatus status,
                                                           @RequestParam(required = false) UUID branchId,
                                                           @RequestParam(defaultValue = "0") int page,
                                                           @RequestParam(defaultValue = "20") int size) {
        return memberService.listMembers(status, branchId, page, size, staffProvider.getStaff(),
                staffProvider.hasRole(Roles.ADMINISTRATOR));
    }

    @PostMapping("/v1/update-requests/{memberId}")
    public MemberUpdateProposalResponse proposeMemberUpdate(@PathVariable UUID memberId,
                                                            @Valid @RequestBody MemberUpdateRequest request) {
        return memberUpdateService.propose(memberId, request, staffProvider.getStaff());
    }

    @GetMapping("/v1/update-requests/mine")
    public PageResponse<MemberUpdateProposalResponse> myMemberUpdates(@RequestParam(defaultValue = "0") int page,
                                                                     @RequestParam(defaultValue = "20") int size) {
        return memberUpdateService.mine(staffProvider.getStaff(), page, size);
    }

    @GetMapping("/v1/member-details/{memberId}")
    public MemberProfileResponse getMember(@PathVariable UUID memberId) {
        return memberService.getMemberProfile(memberId);
    }

    /** bankingbackend answers {"status": "success", "Id": <member ID>}. */
    @PostMapping("/v1/add-member")
    public ResponseEntity<Map<String, Object>> addNewMember(@Valid @RequestBody MemberDetails memberDetails) {
        UUID memberId = memberService.registerNewMember(memberDetails, staffProvider.getStaff());
        return ResponseEntity.ok(Map.of("status", "success", "Id", memberId));
    }

    @PostMapping(value = "v1/kyc-document-upload", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<Map<String, String>> submitKyc(@RequestParam("memberId") UUID memberId,
                                                         @RequestParam("documentType") String documentType,
                                                         @RequestParam("idNumber") String idNumber,
                                                         @RequestParam("file") MultipartFile file) {
        kycService.submitKyc(memberId, documentType, idNumber, file, staffProvider.getStaff());
        return ResponseEntity.ok(Map.of("status", "success", "message", "reviewing Kyc information"));
    }

    @GetMapping("/v1/kyc-document/{memberId}")
    public ResponseEntity<byte[]> getKycDocument(@PathVariable UUID memberId) {
        KycDocument document = kycService.document(memberId, staffProvider.getStaffId(),
                staffProvider.hasRole(Roles.ADMINISTRATOR));
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(document.contentType()))
                .header(HttpHeaders.CONTENT_DISPOSITION, "inline")
                .cacheControl(CacheControl.noStore())
                .body(document.content());
    }
}
