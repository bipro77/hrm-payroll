package com.hrm.payroll.controller;

import com.hrm.payroll.dto.AuditLogResponse;
import com.hrm.payroll.dto.PagedResponse;
import com.hrm.payroll.enums.AuditAction;
import com.hrm.payroll.service.AuditService;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;

/**
 * Read-only access to the audit trail.
 *
 * Base path: /api/admin/audit-logs
 * Access: SUPER_ADMIN only. The audit trail records what ADMIN users do, so
 * ADMIN must not be able to read (or reason about) it. There is deliberately no
 * write, update or delete endpoint.
 */
@RestController
@RequestMapping("/api/admin/audit-logs")
@RequiredArgsConstructor
public class AuditLogController {

    private static final int MAX_PAGE_SIZE = 100;

    private final AuditService auditService;

    @GetMapping
    @PreAuthorize("hasRole('SUPER_ADMIN')")
    public PagedResponse<AuditLogResponse> search(
            @RequestParam(required = false) AuditAction action,
            @RequestParam(required = false) String actor,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant to,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {

        int boundedSize = Math.min(Math.max(size, 1), MAX_PAGE_SIZE);
        Pageable pageable = PageRequest.of(Math.max(page, 0), boundedSize,
                Sort.by(Sort.Order.desc("occurredAt"), Sort.Order.desc("id")));

        Page<AuditLogResponse> result = auditService.search(action, actor, from, to, pageable);

        // Watch the watchers: opening the trail is itself recorded.
        auditService.recordRead(AuditAction.AUDIT_LOG_VIEWED, "AUDIT_LOG", null,
                "action=" + action + " actor=" + actor + " page=" + page);

        return PagedResponse.<AuditLogResponse>builder()
                .content(result.getContent())
                .page(result.getNumber())
                .size(result.getSize())
                .totalElements(result.getTotalElements())
                .totalPages(result.getTotalPages())
                .build();
    }
}
