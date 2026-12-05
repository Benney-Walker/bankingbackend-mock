package com.bynexlabs.bankingbackendmock.controller;

import com.bynexlabs.bankingbackendmock.DTO.branch.BranchResponse;
import com.bynexlabs.bankingbackendmock.service.BranchMockService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/** Branch list (ID and name) for add-staff and member registration. */
@RequiredArgsConstructor
@RestController
@RequestMapping("/api/branch")
public class BranchController {

    private final BranchMockService branchService;

    @GetMapping("/v1/all")
    public List<BranchResponse> allBranches() {
        return branchService.listBranches();
    }
}
