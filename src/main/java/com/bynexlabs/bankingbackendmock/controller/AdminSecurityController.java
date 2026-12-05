package com.bynexlabs.bankingbackendmock.controller;

import com.bynexlabs.bankingbackendmock.DTO.audit.AuditLogEntryResponse;
import com.bynexlabs.bankingbackendmock.DTO.common.PageResponse;
import com.bynexlabs.bankingbackendmock.DTO.staff.StaffResponse;
import com.bynexlabs.bankingbackendmock.enums.AuditAction;
import com.bynexlabs.bankingbackendmock.enums.AuditTargetType;
import com.bynexlabs.bankingbackendmock.security.AuthenticatedStaffProvider;
import com.bynexlabs.bankingbackendmock.service.AuditMockService;
import com.bynexlabs.bankingbackendmock.service.StaffMockService;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;

/** The audit log and account unlocking (ADMINISTRATOR only). */
@RestController
@RequestMapping("/api/admin")
@RequiredArgsConstructor
public class AdminSecurityController {

    private final AuthenticatedStaffProvider staffProvider;
    private final AuditMockService auditService;
    private final StaffMockService staffService;

    @GetMapping("/v1/audit-log")
    public PageResponse<AuditLogEntryResponse> auditLog(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant to,
            @RequestParam(required = false) String actorStaffId,
            @RequestParam(required = false) AuditAction action,
            @RequestParam(required = false) AuditTargetType targetType,
            @RequestParam(required = false) String targetId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return auditService.search(from, to, actorStaffId, action, targetType, targetId, page, size);
    }

    @PostMapping("/v1/staff/{staffId}/unlock")
    public StaffResponse unlock(@PathVariable String staffId) {
        return staffService.unlock(staffId, staffProvider.getStaffId());
    }
}
