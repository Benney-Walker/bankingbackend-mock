package com.bynexlabs.bankingbackendmock.service;

import com.bynexlabs.bankingbackendmock.DTO.branch.BranchCreateRequest;
import com.bynexlabs.bankingbackendmock.DTO.branch.BranchResponse;
import com.bynexlabs.bankingbackendmock.enums.AuditAction;
import com.bynexlabs.bankingbackendmock.enums.AuditTargetType;
import com.bynexlabs.bankingbackendmock.exception.ConflictException;
import com.bynexlabs.bankingbackendmock.store.BranchRecord;
import com.bynexlabs.bankingbackendmock.store.MockDataStore;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

/** Branches: listed for add-staff and member registration, added by administrators (names unique, case ignored). */
@Service
@RequiredArgsConstructor
public class BranchMockService {

    private final MockDataStore store;
    private final ResponseMapper mapper;
    private final AuditMockService auditService;
    private final Clock clock;

    public List<BranchResponse> listBranches() {
        return store.locked(() -> store.getBranches().values().stream().map(mapper::branch).toList());
    }

    public BranchResponse createBranch(BranchCreateRequest request, String actingStaffId) {
        return store.locked(() -> {
            BranchRecord branch = addBranch(request.getName(), request.getLocation(), false);
            auditService.record(actingStaffId, AuditAction.BRANCH_CREATED, AuditTargetType.BRANCH, branch.getId(),
                    branch.getName());
            return mapper.branch(branch);
        });
    }

    /** Shared with first-administrator provisioning. Call inside the store's lock. */
    BranchRecord addBranch(String name, String location, boolean main) {
        String trimmedName = name.trim();
        if (main && store.getBranches().values().stream().anyMatch(BranchRecord::isMain)) {
            throw new ConflictException("A main branch already exists");
        }
        if (store.getBranches().values().stream().anyMatch(branch -> branch.getName().equalsIgnoreCase(trimmedName))) {
            throw new ConflictException("A branch with this name already exists");
        }
        BranchRecord branch = BranchRecord.builder()
                .id(UUID.randomUUID())
                .name(trimmedName)
                .location(location.trim())
                .main(main)
                .createdAt(LocalDateTime.now(clock))
                .build();
        store.getBranches().put(branch.getId(), branch);
        return branch;
    }
}
