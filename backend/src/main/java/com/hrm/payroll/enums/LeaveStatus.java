package com.hrm.payroll.enums;

/**
 * Represents the lifecycle status of a leave request.
 *
 * Transitions:
 *   PENDING → APPROVED
 *   PENDING → REJECTED
 *   PENDING → CANCELLED  (by employee before review)
 */
public enum LeaveStatus {

    PENDING,
    APPROVED,
    REJECTED,
    CANCELLED
}
