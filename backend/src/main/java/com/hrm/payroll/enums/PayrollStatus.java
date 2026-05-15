package com.hrm.payroll.enums;

/**
 * Lifecycle states for a monthly payroll record.
 *
 * Transitions are strictly one-way:
 *   DRAFT → FINALIZED → PAID
 *
 * - DRAFT     : Generated but not yet verified. Can be deleted or recalculated.
 * - FINALIZED : Reviewed and locked by HR. Cannot be deleted; no edits allowed.
 * - PAID      : Salary disbursed. Terminal state.
 */
public enum PayrollStatus {
    DRAFT,
    FINALIZED,
    PAID
}
