package com.bynexlabs.bankingbackendmock.controller;

import com.bynexlabs.bankingbackendmock.DTO.collector.ApproveSubmissionRequest;
import com.bynexlabs.bankingbackendmock.DTO.collector.CollectorSubmissionResponse;
import com.bynexlabs.bankingbackendmock.DTO.common.PageResponse;
import com.bynexlabs.bankingbackendmock.enums.CollectorSubmissionStatus;
import com.bynexlabs.bankingbackendmock.enums.Roles;
import com.bynexlabs.bankingbackendmock.security.AuthenticatedStaffProvider;
import com.bynexlabs.bankingbackendmock.service.CollectorSubmissionMockService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

/** Daily submissions for the office: list, open and approve with the cash counted. */
@RequiredArgsConstructor
@RestController
@RequestMapping("/api/transaction/v1/collector-submissions")
public class CollectorSubmissionController {

    private final CollectorSubmissionMockService submissionService;
    private final AuthenticatedStaffProvider staffProvider;

    @GetMapping
    public PageResponse<CollectorSubmissionResponse> list(
            @RequestParam(defaultValue = "SUBMITTED") CollectorSubmissionStatus status,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return submissionService.list(status, page, size, staffProvider.getStaff(), isAdministrator());
    }

    @GetMapping("/{submissionId}")
    public CollectorSubmissionResponse get(@PathVariable UUID submissionId) {
        return submissionService.get(submissionId, staffProvider.getStaff(), isAdministrator());
    }

    @PostMapping("/{submissionId}/approve")
    public CollectorSubmissionResponse approve(@PathVariable UUID submissionId,
                                               @Valid @RequestBody ApproveSubmissionRequest request) {
        return submissionService.approve(submissionId, request.getCountedAmount(), staffProvider.getStaff(),
                isAdministrator());
    }

    private boolean isAdministrator() {
        return staffProvider.hasRole(Roles.ADMINISTRATOR);
    }
}
