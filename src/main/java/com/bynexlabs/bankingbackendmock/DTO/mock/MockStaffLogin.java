package com.bynexlabs.bankingbackendmock.DTO.mock;

import java.util.List;

/** Mock only: a seeded account to sign in with. */
public record MockStaffLogin(String staffId, String name, List<String> roles, String branchName, String status,
                             String registeredDeviceId) {
}
