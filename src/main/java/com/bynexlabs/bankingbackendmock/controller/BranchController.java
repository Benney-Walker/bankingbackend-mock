package com.bynexlabs.bankingbackendmock.controller;

import com.bynexlabs.bankingbackendmock.DTO.CreationResult;
import com.bynexlabs.bankingbackendmock.DTO.branch.BranchCreateRequest;
import com.bynexlabs.bankingbackendmock.DTO.branch.BranchResponse;
import com.bynexlabs.bankingbackendmock.security.AuthenticatedStaffProvider;
import com.bynexlabs.bankingbackendmock.service.BranchMockService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RequiredArgsConstructor
@RestController
@RequestMapping("/api/v1/branches")
public class BranchController {

    private final BranchMockService branchService;
    private final AuthenticatedStaffProvider staffProvider;

    @GetMapping
    public List<BranchResponse> allBranches() {
        return branchService.listBranches();
    }

    @GetMapping("/{branchId}")
    public BranchResponse getBranch(@PathVariable UUID branchId) {
        return branchService.getBranch(branchId);
    }

    @PostMapping
    public ResponseEntity<BranchResponse> createBranch(@Valid @RequestBody BranchCreateRequest request) {
        BranchResponse branch = branchService.createBranch(request, staffProvider.getStaffId());
        return CreationResult.created(branch).toResponse("/api/v1/branches/{branchId}", branch.id());
    }
}
