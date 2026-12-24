package com.bynexlabs.bankingbackendmock.service;

import com.bynexlabs.bankingbackendmock.DTO.common.PageResponse;
import com.bynexlabs.bankingbackendmock.DTO.member.MemberDetails;
import com.bynexlabs.bankingbackendmock.DTO.member.MemberProfileResponse;
import com.bynexlabs.bankingbackendmock.DTO.member.MemberSummaryResponse;
import com.bynexlabs.bankingbackendmock.DTO.member.MemberUpdateRequest;
import com.bynexlabs.bankingbackendmock.constant.AccountStatus;
import com.bynexlabs.bankingbackendmock.constant.AccountType;
import com.bynexlabs.bankingbackendmock.constant.AuditAction;
import com.bynexlabs.bankingbackendmock.constant.AuditTargetType;
import com.bynexlabs.bankingbackendmock.constant.ErrorCode;
import com.bynexlabs.bankingbackendmock.constant.MembershipStatus;
import com.bynexlabs.bankingbackendmock.exception.BadRequestException;
import com.bynexlabs.bankingbackendmock.exception.ConflictException;
import com.bynexlabs.bankingbackendmock.exception.ForbiddenException;
import com.bynexlabs.bankingbackendmock.exception.ResourceNotFoundException;
import com.bynexlabs.bankingbackendmock.store.AccountRecord;
import com.bynexlabs.bankingbackendmock.store.MemberRecord;
import com.bynexlabs.bankingbackendmock.store.MockDataStore;
import com.bynexlabs.bankingbackendmock.store.StaffRecord;
import com.bynexlabs.bankingbackendmock.util.Dates;
import com.bynexlabs.bankingbackendmock.util.Paging;
import com.bynexlabs.bankingbackendmock.util.PhoneNumbers;
import com.bynexlabs.bankingbackendmock.util.RequestChecks;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.UUID;

/**
 * Members: registration (PENDING, with a shares account and the chosen savings or current account,
 * inactive until KYC), search, list, details and direct contact updates by managers.
 * bankingbackend creates the accounts through RabbitMQ a moment later; the mock creates them at once.
 */
@Service
@RequiredArgsConstructor
public class MemberMockService {

    private final MockDataStore store;
    private final ResponseMapper mapper;
    private final AuditMockService auditService;
    private final Clock clock;

    /** Returns the new member's ID; the controller wraps it as bankingbackend does. */
    /**
     * The answer has no accounts, as bankingbackend's: there a queue opens them after the commit.
     * The mock opens them at once, so the next read of the member shows them.
     */
    public MemberProfileResponse registerNewMember(MemberDetails request, StaffRecord registeredBy) {
        AccountType accountType = parseSelectedAccountType(request.getAccountType());
        LocalDate dateOfBirth = Dates.parseDateOfBirth(request.getDob());
        PhoneNumbers.requireLocalFormat(request.getPhoneNumber());
        return store.locked(() -> {
            store.findBranch(request.getBranchId())
                    .orElseThrow(() -> new ConflictException(ErrorCode.BRANCH_NOT_FOUND, "Branch information cannot be found"));
            requirePhoneFree(request.getPhoneNumber(), null);
            LocalDateTime now = LocalDateTime.now(clock);
            MemberRecord member = MemberRecord.builder()
                    .id(UUID.randomUUID())
                    .firstName(request.getFirstName())
                    .middleName(request.getMiddleName())
                    .lastName(request.getLastName())
                    .dateOfBirth(dateOfBirth)
                    .phoneNumber(request.getPhoneNumber())
                    .residentialAddress(request.getResidentialAddress())
                    .occupation(request.getOccupation())
                    .status(MembershipStatus.PENDING)
                    .registeredByStaffId(registeredBy.getStaffId())
                    .branchId(request.getBranchId())
                    .createdAt(now)
                    .updatedAt(now)
                    .build();
            store.getMembers().put(member.getId(), member);
            openInactiveAccount(member.getId(), AccountType.SHARES, now);
            openInactiveAccount(member.getId(), accountType, now);
            auditService.record(registeredBy.getStaffId(), AuditAction.MEMBER_REGISTERED, AuditTargetType.MEMBER,
                    member.getId(), "Selected account " + accountType);
            MemberProfileResponse profile = mapper.memberProfile(member);
            profile.setAccounts(List.of());
            return profile;
        });
    }

    /** By part of a name, part of a phone number or an exact account number, across every branch. */
    public PageResponse<MemberSummaryResponse> searchMembers(String query, int page, int size, StaffRecord viewer,
                                                             boolean viewerIsAdmin) {
        if (query == null || query.isBlank()) {
            throw new BadRequestException(ErrorCode.SEARCH_QUERY_REQUIRED, "Enter a name, phone number or account number to search");
        }
        RequestChecks.requireValidPage(page, size);
        String needle = query.trim().toLowerCase(Locale.ENGLISH);
        return store.locked(() -> Paging.page(store.getMembers().values().stream()
                .filter(member -> matches(member, needle))
                .sorted(Comparator.comparing(MemberRecord::getLastName).thenComparing(MemberRecord::getFirstName))
                .map(member -> mapper.memberSummary(member,
                        viewerIsAdmin || Objects.equals(member.getBranchId(), viewer.getBranchId())))
                .toList(), page, size));
    }

    /** Newest first. Managers any branch (or one); agents only their own. */
    public PageResponse<MemberSummaryResponse> listMembers(MembershipStatus status, UUID branchId, int page, int size,
                                                           StaffRecord viewer, boolean viewerIsAdmin) {
        UUID branch = branchId;
        if (!viewerIsAdmin) {
            if (viewer.getBranchId() == null) {
                throw new ForbiddenException(ErrorCode.NO_BRANCH_ASSIGNED, "You are not assigned to a branch");
            }
            if (branchId != null && !branchId.equals(viewer.getBranchId())) {
                throw new ForbiddenException(ErrorCode.OTHER_BRANCH_NOT_ALLOWED, "You can only list members of your own branch");
            }
            branch = viewer.getBranchId();
        }
        RequestChecks.requireValidPage(page, size);
        UUID branchFilter = branch;
        return store.locked(() -> Paging.page(store.getMembers().values().stream()
                .filter(member -> branchFilter == null || branchFilter.equals(member.getBranchId()))
                .filter(member -> status == null || status == member.getStatus())
                .sorted(Comparator.comparing(MemberRecord::getCreatedAt).reversed())
                .map(member -> mapper.memberSummary(member, true))
                .toList(), page, size));
    }

    public MemberProfileResponse getMemberProfile(UUID memberId) {
        return store.locked(() -> mapper.memberProfile(findMember(memberId)));
    }

    /** Managers change phone, address and occupation directly. */
    public MemberProfileResponse updateMemberContact(UUID memberId, MemberUpdateRequest request, String actingStaffId) {
        return store.locked(() -> {
            MemberRecord member = findMember(memberId);
            applyContactChange(member, request.getPhoneNumber(), request.getResidentialAddress(), request.getOccupation());
            auditService.record(actingStaffId, AuditAction.MEMBER_CONTACT_UPDATED, AuditTargetType.MEMBER, memberId, null);
            return mapper.memberProfile(member);
        });
    }

    /** Shared with approved update proposals. Call inside the store's lock. */
    void applyContactChange(MemberRecord member, String phoneNumber, String address, String occupation) {
        PhoneNumbers.requireLocalFormat(phoneNumber);
        requirePhoneFree(phoneNumber, member.getId());
        member.setPhoneNumber(phoneNumber);
        member.setResidentialAddress(address);
        member.setOccupation(occupation);
        member.setUpdatedAt(LocalDateTime.now(clock));
    }

    /** Call inside the store's lock. */
    void requirePhoneFree(String phoneNumber, UUID ignoredMemberId) {
        boolean taken = store.getMembers().values().stream()
                .anyMatch(other -> !other.getId().equals(ignoredMemberId) && other.getPhoneNumber().equals(phoneNumber));
        if (taken) {
            throw new ConflictException(ErrorCode.MEMBER_PHONE_TAKEN, "A member with this phone number already exists.");
        }
    }

    private MemberRecord findMember(UUID memberId) {
        return store.findMember(memberId).orElseThrow(() -> new ResourceNotFoundException(ErrorCode.MEMBER_NOT_FOUND, "Member not found"));
    }

    private boolean matches(MemberRecord member, String needle) {
        String name = (member.getFirstName() + " " + Objects.toString(member.getMiddleName(), "") + " "
                + member.getLastName()).toLowerCase(Locale.ENGLISH);
        return name.contains(needle)
                || member.getPhoneNumber().contains(needle)
                || store.accountsOf(member.getId()).stream().anyMatch(account -> account.getAccountNumber().equals(needle));
    }

    private void openInactiveAccount(UUID memberId, AccountType type, LocalDateTime now) {
        AccountRecord account = AccountRecord.builder()
                .accountNumber(store.nextAccountNumber())
                .memberId(memberId)
                .type(type)
                .status(AccountStatus.INACTIVE)
                .currentBalance(BigDecimal.ZERO)
                .availableBalance(BigDecimal.ZERO)
                .createdAt(now)
                .build();
        store.getAccounts().put(account.getAccountNumber(), account);
    }

    private static AccountType parseSelectedAccountType(String requested) {
        try {
            AccountType type = AccountType.valueOf(requested.trim().toUpperCase(Locale.ENGLISH));
            if (type == AccountType.SAVINGS || type == AccountType.CURRENT) {
                return type;
            }
        } catch (IllegalArgumentException | NullPointerException e) {
            // Falls through to the same message as any other unusable value.
        }
        throw new BadRequestException(ErrorCode.INVALID_ACCOUNT_TYPE, "Account type must be SAVINGS or CURRENT");
    }
}
