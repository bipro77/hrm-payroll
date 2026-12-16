package com.hrm.payroll.dto;

import com.hrm.payroll.enums.LeaveType;

/** Working days of one leave type in a year. Pending requests count as used. */
public record LeaveBalance(LeaveType leaveType, int allowance, long used) {

    public long remaining() {
        return Math.max(0, allowance - used);
    }
}
