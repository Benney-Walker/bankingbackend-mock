package com.bynexlabs.bankingbackendmock.service;

import com.bynexlabs.bankingbackendmock.DTO.audit.AuditLogEntryResponse;
import com.bynexlabs.bankingbackendmock.DTO.common.PageResponse;
import com.bynexlabs.bankingbackendmock.constant.AuditAction;
import com.bynexlabs.bankingbackendmock.constant.AuditTargetType;
import com.bynexlabs.bankingbackendmock.constant.ErrorCode;
import com.bynexlabs.bankingbackendmock.exception.BadRequestException;
import com.bynexlabs.bankingbackendmock.store.AuditRecord;
import com.bynexlabs.bankingbackendmock.store.MockDataStore;
import com.bynexlabs.bankingbackendmock.util.Paging;
import com.bynexlabs.bankingbackendmock.util.RequestChecks;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.Instant;
import java.util.Comparator;
import java.util.List;

/** The audit log, kept in memory: written by the other services, read by managers. */
@Service
@RequiredArgsConstructor
public class AuditMockService {

    private final MockDataStore store;
    private final ResponseMapper mapper;
    private final Clock clock;

    /** Call inside the store's lock. actorStaffId is null for system actions. */
    public void record(String actorStaffId, AuditAction action, AuditTargetType targetType, Object targetId,
                       String details) {
        store.getAuditLog().add(AuditRecord.builder()
                .id(store.nextAuditId())
                .occurredAt(Instant.now(clock))
                .actorStaffId(actorStaffId)
                .action(action)
                .targetType(targetType)
                .targetId(targetId == null ? null : targetId.toString())
                .details(details)
                .build());
    }

    /** GET /api/v1/audit-log-entries: newest first, every filter optional. */
    public PageResponse<AuditLogEntryResponse> search(Instant from, Instant to, String actorStaffId, AuditAction action,
                                                      AuditTargetType targetType, String targetId, int page, int size) {
        RequestChecks.requireValidPage(page, size);
        if (from != null && to != null && from.isAfter(to)) {
            throw new BadRequestException(ErrorCode.DATE_RANGE_INVALID, "from can't be after to");
        }
        return store.locked(() -> {
            List<AuditLogEntryResponse> matches = store.getAuditLog().stream()
                    .filter(entry -> from == null || !entry.getOccurredAt().isBefore(from))
                    .filter(entry -> to == null || !entry.getOccurredAt().isAfter(to))
                    .filter(entry -> actorStaffId == null || actorStaffId.equals(entry.getActorStaffId()))
                    .filter(entry -> action == null || action == entry.getAction())
                    .filter(entry -> targetType == null || targetType == entry.getTargetType())
                    .filter(entry -> targetId == null || targetId.equals(entry.getTargetId()))
                    .sorted(Comparator.comparing(AuditRecord::getId).reversed())
                    .map(mapper::audit)
                    .toList();
            return Paging.page(matches, page, size);
        });
    }
}
