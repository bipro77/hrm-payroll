package com.hrm.payroll.service;

import com.hrm.payroll.dto.AuditLogResponse;
import com.hrm.payroll.enums.AuditAction;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

import java.time.Instant;

public interface AuditService {

    /**
     * Records an action performed by the authenticated caller.
     *
     * Joins the caller's transaction, so the entry is committed or rolled back
     * together with the change it describes. If the entry cannot be written the
     * exception propagates and the change fails too (fail closed).
     */
    void record(AuditAction action, String targetType, String targetId, String details);

    /**
     * Records a security event that happens around a failed operation (failed
     * login, rate limiting, token reuse) where the caller's transaction is
     * about to roll back or there is no authenticated user.
     *
     * Runs in its own transaction so the entry survives the rollback. A failure
     * to write is logged and swallowed so it never masks the original error.
     */
    void recordSecurityEvent(AuditAction action, String actor, String targetType,
                             String targetId, String details);

    /**
     * Records that the authenticated caller read sensitive data (someone else's payslip,
     * the employee list with salaries, the audit trail itself).
     *
     * Reads run inside read-only transactions, where a normal audit insert is not allowed, so
     * this writes in its own transaction. A failure to write is logged and swallowed: an
     * audit outage must not take the application's read paths down (the trade-off is a
     * possible gap in the read trail, which the error log makes visible).
     */
    void recordRead(AuditAction action, String targetType, String targetId, String details);

    /** Newest first. Every filter is optional. */
    Page<AuditLogResponse> search(AuditAction action, String actor,
                                  Instant from, Instant to, Pageable pageable);
}
