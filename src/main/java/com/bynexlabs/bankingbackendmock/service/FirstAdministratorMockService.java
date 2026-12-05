package com.bynexlabs.bankingbackendmock.service;

import com.bynexlabs.bankingbackendmock.DTO.provisioning.FirstAdministratorRequest;
import com.bynexlabs.bankingbackendmock.DTO.provisioning.FirstAdministratorResponse;
import com.bynexlabs.bankingbackendmock.DTO.staff.StaffDetails;
import com.bynexlabs.bankingbackendmock.config.MockProperties;
import com.bynexlabs.bankingbackendmock.enums.AuditAction;
import com.bynexlabs.bankingbackendmock.enums.AuditTargetType;
import com.bynexlabs.bankingbackendmock.enums.Roles;
import com.bynexlabs.bankingbackendmock.exception.ConflictException;
import com.bynexlabs.bankingbackendmock.exception.ErrorCodes;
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
import java.util.List;

/**
 * POST /api/provisioning/v1/first-administrator ("Company Backend doc" 4.1). The seed already has
 * an administrator, so this answers 409 ALREADY_PROVISIONED (which the company site treats as
 * success) until the data is emptied; the key checks and validation still run first.
 */
@Service
@RequiredArgsConstructor
public class FirstAdministratorMockService {

    private static final int MIN_KEY_LENGTH = 32;
    private static final String SYSTEM = null;

    private final MockDataStore store;
    private final MockProperties properties;
    private final BranchMockService branchService;
    private final StaffMockService staffService;
    private final AuditMockService auditService;

    /** Off (404) without a key of 32+ characters; a missing or wrong header is 401. */
    public void requireValidKey(String providedKey) {
        String configured = properties.provisioningApiKey();
        if (configured == null || configured.length() < MIN_KEY_LENGTH) {
            throw new ResourceNotFoundException("Not found");
        }
        boolean matches = providedKey != null && MessageDigest.isEqual(
                configured.getBytes(StandardCharsets.UTF_8), providedKey.getBytes(StandardCharsets.UTF_8));
        if (!matches) {
            throw new UnauthorizedException("Invalid provisioning key");
        }
    }

    public FirstAdministratorResponse provision(FirstAdministratorRequest request) {
        LocalDate dateOfBirth = Dates.parseDateOfBirth(request.getDateOfBirth());
        PhoneNumbers.requireLocalFormat(request.getPhoneNumber());
        return store.locked(() -> {
            boolean administratorExists = store.getStaff().values().stream()
                    .anyMatch(staff -> staff.hasRole(Roles.ADMINISTRATOR));
            if (administratorExists) {
                throw new ConflictException("This organization is already set up", ErrorCodes.ALREADY_PROVISIONED);
            }
            BranchRecord branch = branchService.addBranch(request.getMainBranchName(), request.getMainBranchLocation(), true);
            StaffRecord administrator;
            try {
                administrator = staffService.saveNewStaff(toStaffDetails(request, branch), dateOfBirth,
                        List.of(Roles.ADMINISTRATOR));
            } catch (RuntimeException e) {
                // All or nothing, like bankingbackend's single transaction: no branch without its administrator.
                store.getBranches().remove(branch.getId());
                throw e;
            }
            auditService.record(SYSTEM, AuditAction.BRANCH_CREATED, AuditTargetType.BRANCH, branch.getId(),
                    "Main branch " + branch.getName());
            auditService.record(SYSTEM, AuditAction.FIRST_ADMINISTRATOR_PROVISIONED, AuditTargetType.STAFF,
                    administrator.getStaffId(), "Provisioned by the company site");
            return new FirstAdministratorResponse(administrator.getStaffId(), branch.getId());
        });
    }

    private static StaffDetails toStaffDetails(FirstAdministratorRequest request, BranchRecord branch) {
        return StaffDetails.builder()
                .firstName(request.getFirstName())
                .middleName(request.getMiddleName())
                .lastName(request.getLastName())
                .dateOfBirth(request.getDateOfBirth())
                .phoneNumber(request.getPhoneNumber())
                .email(request.getEmail())
                .residentialAddress(request.getResidentialAddress())
                .roles(List.of(Roles.ADMINISTRATOR.name()))
                .branchId(branch.getId())
                .build();
    }
}
