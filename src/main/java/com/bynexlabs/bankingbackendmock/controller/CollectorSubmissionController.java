package com.bynexlabs.bankingbackendmock.controller;

import com.bynexlabs.bankingbackendmock.DTO.collector.CollectorSubmissionResponse;
import com.bynexlabs.bankingbackendmock.DTO.collector.SubmissionStatusRequest;
import com.bynexlabs.bankingbackendmock.DTO.common.PageResponse;
import com.bynexlabs.bankingbackendmock.constant.CollectorSubmissionStatus;
import com.bynexlabs.bankingbackendmock.constant.Roles;
import com.bynexlabs.bankingbackendmock.security.AuthenticatedStaffProvider;
import com.bynexlabs.bankingbackendmock.service.CollectorSubmissionMockService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

/** The office's view of collectors' daily submissions. Agents see only their own branch's. */
@RequiredArgsConstructor
@RestController
@RequestMapping("/api/v1/collector-submissions")
public class CollectorSubmissionController {

    private final CollectorSubmissionMockService submissionService;
    private final AuthenticatedStaffProvider staffProvider;

    @GetMapping
    public PageResponse<CollectorSubmissionResponse> list(
            @RequestParam(defaultValue = "SUBMITTED") CollectorSubmissionStatus status,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return submissionService.list(status, page, size, staffProvider.getStaff(), isManager());
    }

    @GetMapping("/{submissionId}")
    public CollectorSubmissionResponse get(@PathVariable UUID submissionId) {
        return submissionService.get(submissionId, staffProvider.getStaff(), isManager());
    }

    /** APPROVED (the only status that can be set) with the cash counted; a short count is 409. */
    @PatchMapping("/{submissionId}/status")
    public CollectorSubmissionResponse approve(@PathVariable UUID submissionId,
                                               @Valid @RequestBody SubmissionStatusRequest request) {
        return submissionService.approve(submissionId, request.getCountedAmount(), staffProvider.getStaff(),
                isManager());
    }

    private boolean isManager() {
        return staffProvider.hasRole(Roles.MANAGER);
    }
}
