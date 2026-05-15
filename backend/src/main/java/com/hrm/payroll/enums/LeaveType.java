package com.hrm.payroll.enums;

/**
 * Defines the types of leave an employee can apply for.
 * Each type has a default annual entitlement in days.
 */
public enum LeaveType {

    ANNUAL(18, "Annual Leave"),
    SICK(12, "Sick Leave"),
    CASUAL(6, "Casual Leave"),
    MATERNITY(90, "Maternity Leave"),
    UNPAID(0, "Unpaid Leave");

    private final int defaultDaysPerYear;
    private final String displayName;

    LeaveType(int defaultDaysPerYear, String displayName) {
        this.defaultDaysPerYear = defaultDaysPerYear;
        this.displayName = displayName;
    }

    public int getDefaultDaysPerYear() {
        return defaultDaysPerYear;
    }

    public String getDisplayName() {
        return displayName;
    }
}
