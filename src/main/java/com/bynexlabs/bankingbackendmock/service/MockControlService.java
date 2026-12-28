package com.bynexlabs.bankingbackendmock.service;

import com.bynexlabs.bankingbackendmock.DTO.mock.MockInfoResponse;
import com.bynexlabs.bankingbackendmock.DTO.mock.MockStaffLogin;
import com.bynexlabs.bankingbackendmock.config.MockProperties;
import com.bynexlabs.bankingbackendmock.constant.DeviceTieStatus;
import com.bynexlabs.bankingbackendmock.constant.Roles;
import com.bynexlabs.bankingbackendmock.security.Ed25519Signer;
import com.bynexlabs.bankingbackendmock.store.MockDataSeeder;
import com.bynexlabs.bankingbackendmock.store.MockDataStore;
import com.bynexlabs.bankingbackendmock.store.StaffRecord;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.List;

/** Mock only: the information and switches behind /mock/v1, which bankingbackend doesn't have. */
@Service
@RequiredArgsConstructor
public class MockControlService {

    private final MockDataStore store;
    private final MockDataSeeder seeder;
    private final MockProperties properties;
    private final Ed25519Signer signer;

    public MockInfoResponse info() {
        return store.locked(() -> new MockInfoResponse(
                properties.creditUnionName(),
                store.getServiceStatus().name(),
                properties.staffPassword(),
                properties.passwordResetCode(),
                store.getStaff().values().stream().map(this::login).toList(),
                properties.company().setupCode(),
                properties.company().backendBaseUrl(),
                properties.company().keyId(),
                signer.publicKeyRawBase64(),
                (int) store.getDeviceTies().values().stream().filter(tie -> tie.getStatus() == DeviceTieStatus.ACTIVE).count(),
                store.getMembers().size(),
                store.getTransactions().size()));
    }

    /** Back to the seed: every change, session and device setup is forgotten. */
    public MockInfoResponse reset() {
        seeder.reseed();
        return info();
    }

    private MockStaffLogin login(StaffRecord staff) {
        List<String> roles = staff.getRoles().stream().map(Roles::name).toList();
        return new MockStaffLogin(staff.getStaffId(), staff.fullName(), roles, store.branchName(staff.getBranchId()),
                staff.getStatus().name(), staff.getRegisteredDeviceId());
    }
}
