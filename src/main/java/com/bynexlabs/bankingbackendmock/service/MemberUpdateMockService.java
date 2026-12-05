package com.bynexlabs.bankingbackendmock.service;

import com.bynexlabs.bankingbackendmock.DTO.common.PageResponse;
import com.bynexlabs.bankingbackendmock.DTO.member.MemberUpdateProposalResponse;
import com.bynexlabs.bankingbackendmock.DTO.member.MemberUpdateRequest;
import com.bynexlabs.bankingbackendmock.enums.AuditAction;
import com.bynexlabs.bankingbackendmock.enums.AuditTargetType;
import com.bynexlabs.bankingbackendmock.enums.MemberUpdateStatus;
import com.bynexlabs.bankingbackendmock.exception.BadRequestException;
import com.bynexlabs.bankingbackendmock.exception.ConflictException;
import com.bynexlabs.bankingbackendmock.exception.ResourceNotFoundException;
import com.bynexlabs.bankingbackendmock.store.MemberRecord;
import com.bynexlabs.bankingbackendmock.store.MemberUpdateProposalRecord;
import com.bynexlabs.bankingbackendmock.store.MockDataStore;
import com.bynexlabs.bankingbackendmock.store.StaffRecord;
import com.bynexlabs.bankingbackendmock.util.Paging;
import com.bynexlabs.bankingbackendmock.util.PhoneNumbers;
import com.bynexlabs.bankingbackendmock.util.RequestChecks;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.Locale;
import java.util.Objects;
import java.util.UUID;

/**
 * Member update approval (owner decisions 2026-11-23): staff propose a new phone, address and
 * occupation for any branch's member; one waiting proposal per member; administrators approve
 * (the change is applied) or reject with a reason. Reviewed proposals are final.
 */
@Service
@RequiredArgsConstructor
public class MemberUpdateMockService {

    private final MockDataStore store;
    private final ResponseMapper mapper;
    private final MemberMockService memberService;
    private final AuditMockService auditService;
    private final Clock clock;

    public MemberUpdateProposalResponse propose(UUID memberId, MemberUpdateRequest request, StaffRecord staff) {
        PhoneNumbers.requireLocalFormat(request.getPhoneNumber());
        return store.locked(() -> {
            MemberRecord member = store.findMember(memberId)
                    .orElseThrow(() -> new ResourceNotFoundException("Member not found"));
            memberService.requirePhoneFree(request.getPhoneNumber(), memberId);
            boolean unchanged = Objects.equals(member.getPhoneNumber(), request.getPhoneNumber())
                    && Objects.equals(member.getResidentialAddress(), request.getResidentialAddress())
                    && Objects.equals(member.getOccupation(), request.getOccupation());
            if (unchanged) {
                throw new BadRequestException("Nothing to change: these are the member's current details");
            }
            boolean pending = store.getMemberUpdateProposals().values().stream()
                    .anyMatch(proposal -> proposal.getMemberId().equals(memberId)
                            && proposal.getStatus() == MemberUpdateStatus.PENDING);
            if (pending) {
                throw new ConflictException("This member already has a change waiting for approval");
            }
            MemberUpdateProposalRecord proposal = MemberUpdateProposalRecord.builder()
                    .id(UUID.randomUUID())
                    .memberId(memberId)
                    .status(MemberUpdateStatus.PENDING)
                    .phoneNumber(request.getPhoneNumber())
                    .residentialAddress(request.getResidentialAddress())
                    .occupation(request.getOccupation())
                    .requestedByStaffId(staff.getStaffId())
                    .requestedAt(LocalDateTime.now(clock))
                    .build();
            store.getMemberUpdateProposals().put(proposal.getId(), proposal);
            auditService.record(staff.getStaffId(), AuditAction.MEMBER_UPDATE_REQUESTED, AuditTargetType.REQUEST,
                    proposal.getId(), "Member " + memberId);
            return mapper.proposal(proposal);
        });
    }

    /** The proposals this staff member made, newest first. */
    public PageResponse<MemberUpdateProposalResponse> mine(StaffRecord staff, int page, int size) {
        RequestChecks.requireValidPage(page, size);
        return store.locked(() -> Paging.page(store.getMemberUpdateProposals().values().stream()
                .filter(proposal -> proposal.getRequestedByStaffId().equals(staff.getStaffId()))
                .sorted(Comparator.comparing(MemberUpdateProposalRecord::getRequestedAt).reversed())
                .map(mapper::proposal)
                .toList(), page, size));
    }

    /** Administrators' list, newest first, optionally by status. */
    public PageResponse<MemberUpdateProposalResponse> list(MemberUpdateStatus status, int page, int size) {
        RequestChecks.requireValidPage(page, size);
        return store.locked(() -> Paging.page(store.getMemberUpdateProposals().values().stream()
                .filter(proposal -> status == null || proposal.getStatus() == status)
                .sorted(Comparator.comparing(MemberUpdateProposalRecord::getRequestedAt).reversed())
                .map(mapper::proposal)
                .toList(), page, size));
    }

    public MemberUpdateProposalResponse approve(UUID requestId, StaffRecord admin) {
        return store.locked(() -> {
            MemberUpdateProposalRecord proposal = pendingProposal(requestId);
            MemberRecord member = store.getMembers().get(proposal.getMemberId());
            memberService.applyContactChange(member, proposal.getPhoneNumber(), proposal.getResidentialAddress(),
                    proposal.getOccupation());
            markReviewed(proposal, MemberUpdateStatus.APPROVED, admin, null);
            auditService.record(admin.getStaffId(), AuditAction.MEMBER_UPDATE_APPROVED, AuditTargetType.REQUEST,
                    requestId, null);
            return mapper.proposal(proposal);
        });
    }

    public MemberUpdateProposalResponse reject(UUID requestId, String reason, StaffRecord admin) {
        if (reason == null || reason.isBlank()) {
            throw new BadRequestException("A rejection reason is required");
        }
        return store.locked(() -> {
            MemberUpdateProposalRecord proposal = pendingProposal(requestId);
            markReviewed(proposal, MemberUpdateStatus.REJECTED, admin, reason.trim());
            auditService.record(admin.getStaffId(), AuditAction.MEMBER_UPDATE_REJECTED, AuditTargetType.REQUEST,
                    requestId, "Reason: " + reason.trim());
            return mapper.proposal(proposal);
        });
    }

    private MemberUpdateProposalRecord pendingProposal(UUID requestId) {
        MemberUpdateProposalRecord proposal = store.getMemberUpdateProposals().get(requestId);
        if (proposal == null) {
            throw new ResourceNotFoundException("Update request not found");
        }
        if (proposal.getStatus() != MemberUpdateStatus.PENDING) {
            throw new ConflictException("This request was already " + proposal.getStatus().name().toLowerCase(Locale.ENGLISH));
        }
        return proposal;
    }

    private void markReviewed(MemberUpdateProposalRecord proposal, MemberUpdateStatus status, StaffRecord admin,
                              String reason) {
        proposal.setStatus(status);
        proposal.setReviewedByStaffId(admin.getStaffId());
        proposal.setReviewedAt(LocalDateTime.now(clock));
        proposal.setRejectionReason(reason);
    }
}
