package com.hrm.payroll.dto;

import com.hrm.payroll.enums.LeaveType;

import java.time.LocalDate;

/**
 * Values to pre-fill the leave form with. Nothing has been saved.
 *
 * @param leaveType null when the sentence does not say what kind of leave it is
 */
public record LeaveDraftResponse(LeaveType leaveType, LocalDate startDate, LocalDate endDate, String reason) {
}
