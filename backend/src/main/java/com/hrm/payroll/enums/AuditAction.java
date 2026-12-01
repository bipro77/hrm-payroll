package com.hrm.payroll.enums;

/**
 * Actions that are written to the audit trail.
 *
 * Stored by name in audit_logs.action (VARCHAR 40), so a constant must never be
 * renamed once released, and every name must stay within 40 characters.
 */
public enum AuditAction {

    // ── Authentication and sessions ──────────────────────────────────────────
    LOGIN_FAILED,
    LOGIN_BLOCKED_RATE_LIMIT,
    REFRESH_TOKEN_REUSE_DETECTED,
    PASSWORD_CHANGED,

    // ── User administration ──────────────────────────────────────────────────
    USER_REGISTERED,
    USER_ROLE_CHANGED,
    USER_STATUS_CHANGED,

    // ── Employees ────────────────────────────────────────────────────────────
    EMPLOYEE_DELETED,

    // ── Payroll ──────────────────────────────────────────────────────────────
    PAYROLL_GENERATED,
    PAYROLL_BULK_GENERATED,
    PAYROLL_STATUS_CHANGED,
    PAYROLL_DELETED
}
