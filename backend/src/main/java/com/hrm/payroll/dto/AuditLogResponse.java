package com.hrm.payroll.dto;

import com.hrm.payroll.enums.AuditAction;

import java.time.Instant;

/** Read-only view of one audit entry. */
public record AuditLogResponse(
        Long id,
        Instant occurredAt,
        String actor,
        AuditAction action,
        String targetType,
        String targetId,
        String details
) {
}
