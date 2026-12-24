package com.bynexlabs.bankingbackendmock.store;

import com.bynexlabs.bankingbackendmock.constant.AuditAction;
import com.bynexlabs.bankingbackendmock.constant.AuditTargetType;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;

/** One audit log entry held in memory. actorStaffId is null for system actions. */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AuditRecord {

    private Long id;
    private Instant occurredAt;
    private String actorStaffId;
    private AuditAction action;
    private AuditTargetType targetType;
    private String targetId;
    private String details;
}
