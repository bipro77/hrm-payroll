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
    USER_LINKED_TO_EMPLOYEE,
    INVITATION_SENT,

    // ── Employees ────────────────────────────────────────────────────────────
    EMPLOYEE_CREATED,
    EMPLOYEE_DELETED,
    PROFILE_CONTACT_UPDATED,

    // ── Payroll ──────────────────────────────────────────────────────────────
    PAYROLL_GENERATED,
    PAYROLL_BULK_GENERATED,
    PAYROLL_STATUS_CHANGED,
    PAYROLL_DELETED,

    // ── Attendance ───────────────────────────────────────────────────────────
    ATTENDANCE_AUTO_MARKED,

    // ── Leave ────────────────────────────────────────────────────────────────
    LEAVE_CANCELLED,

    // ── Sensitive reads (privileged users reading other people's data) ───────
    // One entry per request, never one per row. A person reading their own record is not logged.
    PAYROLL_VIEWED,
    PAYROLL_LIST_VIEWED,
    EMPLOYEE_VIEWED,
    EMPLOYEE_LIST_VIEWED,
    AUDIT_LOG_VIEWED
}
