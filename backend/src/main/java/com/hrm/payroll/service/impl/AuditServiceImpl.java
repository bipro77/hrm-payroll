package com.hrm.payroll.service.impl;

import com.hrm.payroll.dto.AuditLogResponse;
import com.hrm.payroll.entity.AuditLog;
import com.hrm.payroll.enums.AuditAction;
import com.hrm.payroll.repository.AuditLogRepository;
import com.hrm.payroll.service.AuditService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Instant;

@Slf4j
@Service
public class AuditServiceImpl implements AuditService {

    /** Actor used when no authenticated user is present (startup seeding, scheduled jobs). */
    static final String SYSTEM_ACTOR = "system";

    // Must match the column lengths in V3__create_audit_logs.sql.
    private static final int MAX_ACTOR = 100;
    private static final int MAX_TARGET_TYPE = 40;
    private static final int MAX_TARGET_ID = 64;
    private static final int MAX_DETAILS = 500;

    private final AuditLogRepository auditLogRepository;
    private final TransactionTemplate independentTransaction;

    public AuditServiceImpl(AuditLogRepository auditLogRepository,
                            PlatformTransactionManager transactionManager) {
        this.auditLogRepository = auditLogRepository;
        this.independentTransaction = new TransactionTemplate(transactionManager);
        this.independentTransaction.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
    }

    @Override
    @Transactional
    public void record(AuditAction action, String targetType, String targetId, String details) {
        auditLogRepository.save(build(action, currentActor(), targetType, targetId, details));
    }

    @Override
    public void recordSecurityEvent(AuditAction action, String actor, String targetType,
                                    String targetId, String details) {
        writeIndependently(build(action, actor, targetType, targetId, details));
    }

    @Override
    public void recordRead(AuditAction action, String targetType, String targetId, String details) {
        writeIndependently(build(action, currentActor(), targetType, targetId, details));
    }

    /** Own transaction, and a failure is logged but never thrown (see the interface docs). */
    private void writeIndependently(AuditLog entry) {
        try {
            independentTransaction.executeWithoutResult(status -> auditLogRepository.save(entry));
        } catch (RuntimeException ex) {
            // Never let a logging failure replace the real error or break a read path.
            log.error("Could not write audit entry action={} actor={}",
                    entry.getAction(), entry.getActor(), ex);
        }
    }

    @Override
    @Transactional(readOnly = true)
    public Page<AuditLogResponse> search(AuditAction action, String actor,
                                         Instant from, Instant to, Pageable pageable) {
        Specification<AuditLog> spec = (root, query, cb) -> cb.conjunction();

        if (action != null) {
            spec = spec.and((root, query, cb) -> cb.equal(root.get("action"), action));
        }
        if (actor != null && !actor.isBlank()) {
            String wanted = actor.trim().toLowerCase();
            spec = spec.and((root, query, cb) -> cb.equal(cb.lower(root.get("actor")), wanted));
        }
        if (from != null) {
            spec = spec.and((root, query, cb) -> cb.greaterThanOrEqualTo(root.get("occurredAt"), from));
        }
        if (to != null) {
            spec = spec.and((root, query, cb) -> cb.lessThanOrEqualTo(root.get("occurredAt"), to));
        }

        return auditLogRepository.findAll(spec, pageable).map(AuditServiceImpl::toResponse);
    }

    // ── Helpers ──────────────────────────────────────────────────────────────

    private static AuditLog build(AuditAction action, String actor, String targetType,
                                  String targetId, String details) {
        return AuditLog.builder()
                .occurredAt(Instant.now())
                .actor(truncate(blankToDefault(actor, SYSTEM_ACTOR), MAX_ACTOR))
                .action(action)
                .targetType(truncate(targetType, MAX_TARGET_TYPE))
                .targetId(truncate(targetId, MAX_TARGET_ID))
                .details(truncate(details, MAX_DETAILS))
                .build();
    }

    private static String currentActor() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null
                || !authentication.isAuthenticated()
                || authentication instanceof AnonymousAuthenticationToken) {
            return SYSTEM_ACTOR;
        }
        return authentication.getName();
    }

    private static String blankToDefault(String value, String fallback) {
        return value == null || value.isBlank() ? fallback : value.trim();
    }

    private static String truncate(String value, int max) {
        if (value == null) {
            return null;
        }
        return value.length() <= max ? value : value.substring(0, max);
    }

    private static AuditLogResponse toResponse(AuditLog entry) {
        return new AuditLogResponse(
                entry.getId(), entry.getOccurredAt(), entry.getActor(), entry.getAction(),
                entry.getTargetType(), entry.getTargetId(), entry.getDetails());
    }
}
