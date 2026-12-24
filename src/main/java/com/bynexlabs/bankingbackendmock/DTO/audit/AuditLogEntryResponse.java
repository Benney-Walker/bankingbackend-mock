package com.bynexlabs.bankingbackendmock.DTO.audit;

import com.bynexlabs.bankingbackendmock.constant.AuditAction;
import com.bynexlabs.bankingbackendmock.constant.AuditTargetType;

import java.time.Instant;

/** One audit log entry. actorStaffId is null for automated actions and unverified sign-in attempts. */
public record AuditLogEntryResponse(Long id, Instant occurredAt, String actorStaffId, AuditAction action,
                                    AuditTargetType targetType, String targetId, String details) {
}
