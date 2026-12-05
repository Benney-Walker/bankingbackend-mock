package com.bynexlabs.bankingbackendmock.DTO.branch;


import java.util.UUID;

/**
 * A branch as listed for add-staff and member registration: only its ID and name (owner
 * decision 2026-11-16).
 */
public record BranchResponse(UUID id, String name) {
}
