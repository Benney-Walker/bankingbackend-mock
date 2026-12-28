package com.bynexlabs.bankingbackendmock.service;

import com.bynexlabs.bankingbackendmock.DTO.provisioning.ManagerInfo;
import com.bynexlabs.bankingbackendmock.DTO.provisioning.ProvisioningRequest;
import com.bynexlabs.bankingbackendmock.DTO.provisioning.ProvisioningResponse;
import com.bynexlabs.bankingbackendmock.DTO.staff.StaffDetails;
import com.bynexlabs.bankingbackendmock.config.MockProperties;
import com.bynexlabs.bankingbackendmock.constant.AuditAction;
import com.bynexlabs.bankingbackendmock.constant.AuditTargetType;
import com.bynexlabs.bankingbackendmock.constant.ErrorCode;
import com.bynexlabs.bankingbackendmock.constant.Gender;
import com.bynexlabs.bankingbackendmock.constant.Roles;
import com.bynexlabs.bankingbackendmock.exception.ResourceNotFoundException;
import com.bynexlabs.bankingbackendmock.exception.UnauthorizedException;
import com.bynexlabs.bankingbackendmock.store.BranchRecord;
import com.bynexlabs.bankingbackendmock.store.MockDataStore;
import com.bynexlabs.bankingbackendmock.store.StaffRecord;
import com.bynexlabs.bankingbackendmock.util.Dates;
import com.bynexlabs.bankingbackendmock.util.PhoneNumbers;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

/**
 * POST /api/v1/provisioning/setup, as bankingbackend's ProvisioningService: the company backend
 * sets up the main branch and the first manager. Once a manager exists nothing is created and the
 * answer names that manager with alreadyProvisioned true. The seed always has a manager (PC900100),
 * so the mock gives that answer; the create path is kept so the contract stays the same.
 */
@Service
@RequiredArgsConstructor
public class ProvisioningMockService {

    private static final int MIN_KEY_LENGTH = 32;
    private static final String SYSTEM = null;

    private final MockDataStore store;
    private final MockProperties properties;
    private final BranchMockService branchService;
    private final StaffMockService staffService;
    private final AuditMockService auditService;

    /** Off (404) without a key of 32+ characters; a wrong key is 401. Constant-time compare. */
    public void requireValidKey(String providedKey) {
        String configured = properties.provisioningApiKey();
        if (configured == null || configured.length() < MIN_KEY_LENGTH) {
            throw new ResourceNotFoundException(ErrorCode.PROVISIONING_DISABLED, "Not found");
        }
        boolean matches = providedKey != null && MessageDigest.isEqual(
                configured.getBytes(StandardCharsets.UTF_8), providedKey.getBytes(StandardCharsets.UTF_8));
        if (!matches) {
            throw new UnauthorizedException(ErrorCode.INVALID_PROVISIONING_KEY, "Invalid provisioning key");
        }
    }

    public ProvisioningResponse provision(String jobId, ProvisioningRequest request) {
        return store.locked(() -> {
            Optional<StaffRecord> firstManager = store.getStaff().values().stream()
                    .filter(staff -> staff.hasRole(Roles.MANAGER))
                    .min(Comparator.comparing(StaffRecord::getStaffId));
            if (firstManager.isPresent()) {
                return new ProvisioningResponse(firstManager.get().getStaffId(), jobId, true);
            }
            ManagerInfo info = request.managerInfo();
            LocalDate dateOfBirth = Dates.parseDateOfBirth(info.dateOfBirth());
            PhoneNumbers.requireLocalFormat(info.phoneNumber());
            BranchRecord branch = branchService.addBranch(request.branchInfo().branchName(),
                    request.branchInfo().location(), true);
            StaffRecord manager;
            try {
                manager = staffService.saveNewStaff(toStaffDetails(info, branch), dateOfBirth, List.of(Roles.MANAGER),
                        Gender.valueOf(info.gender().trim().toUpperCase(Locale.ROOT)));
            } catch (RuntimeException e) {
                // All or nothing, like bankingbackend's single transaction: no branch without its manager.
                store.getBranches().remove(branch.getId());
                throw e;
            }
            auditService.record(SYSTEM, AuditAction.BRANCH_CREATED, AuditTargetType.BRANCH, branch.getId(),
                    "Main branch " + branch.getName() + ", created with the first administrator");
            auditService.record(SYSTEM, AuditAction.FIRST_ADMINISTRATOR_PROVISIONED, AuditTargetType.STAFF,
                    manager.getStaffId(), "Provisioned by the company site, roles " + List.of(Roles.MANAGER));
            return new ProvisioningResponse(manager.getStaffId(), jobId, false);
        });
    }

    private static StaffDetails toStaffDetails(ManagerInfo info, BranchRecord branch) {
        return StaffDetails.builder()
                .firstName(info.firstName())
                .middleName(info.middleName())
                .lastName(info.lastName())
                .dateOfBirth(info.dateOfBirth())
                .phoneNumber(info.phoneNumber())
                .email(info.email())
                .residentialAddress(info.residentialAddress())
                .roles(List.of(Roles.MANAGER.name()))
                .branchId(branch.getId())
                .build();
    }
}
