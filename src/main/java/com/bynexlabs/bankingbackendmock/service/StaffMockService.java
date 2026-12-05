package com.bynexlabs.bankingbackendmock.service;

import com.bynexlabs.bankingbackendmock.DTO.staff.StaffDetails;
import com.bynexlabs.bankingbackendmock.DTO.staff.StaffResponse;
import com.bynexlabs.bankingbackendmock.DTO.staff.StaffRolesRequest;
import com.bynexlabs.bankingbackendmock.DTO.staff.StaffUpdateRequest;
import com.bynexlabs.bankingbackendmock.enums.AuditAction;
import com.bynexlabs.bankingbackendmock.enums.AuditTargetType;
import com.bynexlabs.bankingbackendmock.enums.Roles;
import com.bynexlabs.bankingbackendmock.enums.StaffStatus;
import com.bynexlabs.bankingbackendmock.exception.BadRequestException;
import com.bynexlabs.bankingbackendmock.exception.ConflictException;
import com.bynexlabs.bankingbackendmock.exception.ForbiddenException;
import com.bynexlabs.bankingbackendmock.exception.ResourceNotFoundException;
import com.bynexlabs.bankingbackendmock.store.BranchRecord;
import com.bynexlabs.bankingbackendmock.store.MockDataStore;
import com.bynexlabs.bankingbackendmock.store.StaffRecord;
import com.bynexlabs.bankingbackendmock.util.Dates;
import com.bynexlabs.bankingbackendmock.util.PhoneNumbers;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.security.SecureRandom;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Base64;
import java.util.Collection;
import java.util.EnumSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

/**
 * Staff management with bankingbackend's safeguards: no self-deactivation or self-demotion, always
 * one active administrator, one active agent per branch, COLLECTOR never combined with another
 * role, collectors' phones released by their branch's agent or an administrator.
 */
@Service
@RequiredArgsConstructor
public class StaffMockService {

    private static final int RANDOM_PASSWORD_BYTES = 32;

    private final MockDataStore store;
    private final ResponseMapper mapper;
    private final SessionMockService sessionService;
    private final AuditMockService auditService;
    private final Clock clock;
    private final SecureRandom random = new SecureRandom();

    /** Agents see their own branch's staff; administrators see everyone. */
    public List<StaffResponse> listStaff(StaffRecord viewer) {
        return store.locked(() -> store.getStaff().values().stream()
                .filter(staff -> !viewer.hasRole(Roles.AGENT) || Objects.equals(staff.getBranchId(), viewer.getBranchId()))
                .map(mapper::staff)
                .toList());
    }

    public StaffResponse getStaff(String staffId) {
        return store.locked(() -> mapper.staff(findStaff(staffId)));
    }

    public StaffResponse updateStaffProfile(String staffId, StaffUpdateRequest request) {
        LocalDate dateOfBirth = Dates.parseDateOfBirth(request.getDateOfBirth());
        PhoneNumbers.requireLocalFormat(request.getPhoneNumber());
        return store.locked(() -> {
            StaffRecord staff = findStaff(staffId);
            requireNoDuplicate(request.getFirstName(), request.getLastName(), dateOfBirth, request.getPhoneNumber(),
                    request.getEmail(), staffId);
            staff.setFirstName(request.getFirstName());
            staff.setMiddleName(request.getMiddleName());
            staff.setLastName(request.getLastName());
            staff.setDateOfBirth(dateOfBirth);
            staff.setPhoneNumber(request.getPhoneNumber());
            staff.setEmail(request.getEmail());
            staff.setResidentialAddress(request.getResidentialAddress());
            staff.setUpdatedAt(LocalDateTime.now(clock));
            auditService.record(null, AuditAction.STAFF_PROFILE_UPDATED, AuditTargetType.STAFF, staffId, null);
            return mapper.staff(staff);
        });
    }

    public StaffResponse updateStaffRoles(String staffId, StaffRolesRequest request, String actingStaffId) {
        Set<Roles> requested = EnumSet.noneOf(Roles.class);
        requested.addAll(parseRoles(request.getRoles()));
        requireValidRoleCombination(requested);
        return store.locked(() -> {
            StaffRecord staff = findStaff(staffId);
            Set<Roles> before = staff.getRoles().isEmpty() ? EnumSet.noneOf(Roles.class) : EnumSet.copyOf(staff.getRoles());
            if (requested.contains(Roles.AGENT) && !before.contains(Roles.AGENT) && staff.isActive()) {
                requireNoOtherActiveAgent(staff.getBranchId(), staffId);
            }
            if (before.contains(Roles.ADMINISTRATOR) && !requested.contains(Roles.ADMINISTRATOR)) {
                if (staffId.equals(actingStaffId)) {
                    throw new ConflictException("You cannot remove your own ADMINISTRATOR role");
                }
                if (staff.isActive()) {
                    requireAnotherActiveAdministrator(staffId);
                }
            }
            staff.setRoles(new ArrayList<>(requested));
            staff.setUpdatedAt(LocalDateTime.now(clock));
            if (!before.equals(requested)) {
                auditService.record(actingStaffId, AuditAction.STAFF_ROLES_CHANGED, AuditTargetType.STAFF, staffId,
                        "Roles " + before + " -> " + requested);
                sessionService.endAll(staffId);
            }
            return mapper.staff(staff);
        });
    }

    public StaffResponse deactivateStaff(String staffId, String actingStaffId) {
        return store.locked(() -> {
            StaffRecord staff = findStaff(staffId);
            if (staffId.equals(actingStaffId)) {
                throw new ConflictException("You cannot deactivate your own account");
            }
            if (!staff.isActive()) {
                return mapper.staff(staff);
            }
            if (staff.hasRole(Roles.ADMINISTRATOR)) {
                requireAnotherActiveAdministrator(staffId);
            }
            staff.setStatus(StaffStatus.INACTIVE);
            staff.setUpdatedAt(LocalDateTime.now(clock));
            auditService.record(actingStaffId, AuditAction.STAFF_DEACTIVATED, AuditTargetType.STAFF, staffId, null);
            sessionService.endAll(staffId);
            return mapper.staff(staff);
        });
    }

    public StaffResponse reactivateStaff(String staffId, String actingStaffId) {
        return store.locked(() -> {
            StaffRecord staff = findStaff(staffId);
            if (!staff.isActive()) {
                if (staff.hasRole(Roles.AGENT)) {
                    requireNoOtherActiveAgent(staff.getBranchId(), staffId);
                }
                staff.setStatus(StaffStatus.ACTIVE);
                staff.setUpdatedAt(LocalDateTime.now(clock));
                auditService.record(actingStaffId, AuditAction.STAFF_REACTIVATED, AuditTargetType.STAFF, staffId, null);
            }
            return mapper.staff(staff);
        });
    }

    /** add-staff: no password in the request; a random one nobody knows until it's reset. */
    public void addNewStaff(StaffDetails details, String actingStaffId) {
        LocalDate dateOfBirth = Dates.parseDateOfBirth(details.getDateOfBirth());
        PhoneNumbers.requireLocalFormat(details.getPhoneNumber());
        List<Roles> roles = parseRoles(details.getRoles());
        requireValidRoleCombination(roles);
        store.locked(() -> {
            StaffRecord staff = saveNewStaff(details, dateOfBirth, roles);
            auditService.record(actingStaffId, AuditAction.STAFF_CREATED, AuditTargetType.STAFF, staff.getStaffId(),
                    "Roles " + roles);
        });
    }

    /** Shared with first-administrator provisioning. Call inside the store's lock. */
    StaffRecord saveNewStaff(StaffDetails details, LocalDate dateOfBirth, List<Roles> roles) {
        requireNoDuplicate(details.getFirstName(), details.getLastName(), dateOfBirth, details.getPhoneNumber(),
                details.getEmail(), "");
        BranchRecord branch = store.findBranch(details.getBranchId())
                .orElseThrow(() -> new ConflictException("Branch not found"));
        if (roles.contains(Roles.AGENT)) {
            requireNoOtherActiveAgent(branch.getId(), "");
        }
        LocalDateTime now = LocalDateTime.now(clock);
        StaffRecord staff = StaffRecord.builder()
                .staffId(store.nextStaffId())
                .firstName(details.getFirstName())
                .middleName(details.getMiddleName())
                .lastName(details.getLastName())
                .dateOfBirth(dateOfBirth)
                .phoneNumber(details.getPhoneNumber())
                .email(details.getEmail())
                .residentialAddress(details.getResidentialAddress())
                .branchId(branch.getId())
                .roles(new ArrayList<>(roles))
                .status(StaffStatus.ACTIVE)
                .password(randomPassword())
                .createdAt(now)
                .updatedAt(now)
                .build();
        store.getStaff().put(staff.getStaffId(), staff);
        return staff;
    }

    /** Releases a collector's phone and signs them out. Agents: their own branch's collectors only. */
    public void releaseCollectorDevice(String collectorStaffId, StaffRecord releasedBy, boolean releasedByAdmin) {
        store.locked(() -> {
            StaffRecord collector = store.findStaff(collectorStaffId).filter(StaffRecord::isCollector)
                    .orElseThrow(() -> new ResourceNotFoundException("Collector not found"));
            if (!releasedByAdmin && !Objects.equals(releasedBy.getBranchId(), collector.getBranchId())) {
                throw new ForbiddenException("This collector is from another branch");
            }
            if (collector.getRegisteredDeviceId() == null) {
                throw new ConflictException("This collector has no registered phone");
            }
            collector.setRegisteredDeviceId(null);
            collector.setDeviceRegisteredAt(null);
            sessionService.endAll(collector.getStaffId());
            auditService.record(releasedBy.getStaffId(), AuditAction.COLLECTOR_DEVICE_RELEASED, AuditTargetType.STAFF,
                    collectorStaffId, "Released by " + releasedBy.getStaffId());
        });
    }

    /** Unlocks an account locked after 5 wrong passwords. */
    public StaffResponse unlock(String staffId, String actingStaffId) {
        return store.locked(() -> {
            StaffRecord staff = findStaff(staffId);
            if (staff.getLockedAt() == null) {
                throw new ConflictException("This account isn't locked");
            }
            staff.setLockedAt(null);
            staff.setFailedLoginAttempts(0);
            auditService.record(actingStaffId, AuditAction.STAFF_UNLOCKED, AuditTargetType.STAFF, staffId, null);
            return mapper.staff(staff);
        });
    }

    private StaffRecord findStaff(String staffId) {
        return store.findStaff(staffId).orElseThrow(() -> new ResourceNotFoundException("Staff not found"));
    }

    private void requireNoDuplicate(String firstName, String lastName, LocalDate dateOfBirth, String phoneNumber,
                                    String email, String ignoredStaffId) {
        Collection<StaffRecord> others = store.getStaff().values().stream()
                .filter(staff -> !staff.getStaffId().equals(ignoredStaffId))
                .toList();
        if (others.stream().anyMatch(staff -> staff.getFirstName().equals(firstName)
                && staff.getLastName().equals(lastName) && staff.getDateOfBirth().equals(dateOfBirth))) {
            throw new ConflictException("Staff already exist");
        }
        if (others.stream().anyMatch(staff -> staff.getPhoneNumber().equals(phoneNumber))) {
            throw new ConflictException("Phone number already exist");
        }
        if (others.stream().anyMatch(staff -> staff.getEmail().equals(email))) {
            throw new ConflictException("Email already exist");
        }
    }

    private void requireAnotherActiveAdministrator(String staffId) {
        boolean another = store.getStaff().values().stream()
                .anyMatch(staff -> !staff.getStaffId().equals(staffId) && staff.isActive()
                        && staff.hasRole(Roles.ADMINISTRATOR));
        if (!another) {
            throw new ConflictException("At least one active ADMINISTRATOR is required");
        }
    }

    private void requireNoOtherActiveAgent(UUID branchId, String staffId) {
        BranchRecord branch = store.findBranch(branchId)
                .orElseThrow(() -> new ResourceNotFoundException("Branch not found"));
        boolean agentThere = store.getStaff().values().stream()
                .anyMatch(staff -> !staff.getStaffId().equals(staffId) && staff.isActive()
                        && staff.hasRole(Roles.AGENT) && branch.getId().equals(staff.getBranchId()));
        if (agentThere) {
            throw new ConflictException("Branch " + branch.getName() + " already has an active agent");
        }
    }

    private static void requireValidRoleCombination(Collection<Roles> roles) {
        if (roles.contains(Roles.COLLECTOR) && roles.size() > 1) {
            throw new BadRequestException("COLLECTOR can't be combined with other roles");
        }
    }

    private static List<Roles> parseRoles(List<String> requestedRoles) {
        List<Roles> roles = new ArrayList<>();
        for (String requested : requestedRoles) {
            try {
                roles.add(Roles.valueOf(requested.toUpperCase()));
            } catch (IllegalArgumentException | NullPointerException e) {
                throw new BadRequestException("Invalid role: " + requested
                        + ". Allowed roles: " + Arrays.toString(Roles.values()));
            }
        }
        return roles;
    }

    private String randomPassword() {
        byte[] bytes = new byte[RANDOM_PASSWORD_BYTES];
        random.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }
}
