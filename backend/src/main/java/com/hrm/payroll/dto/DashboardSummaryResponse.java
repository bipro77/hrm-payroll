package com.hrm.payroll.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/**
 * Totals behind the dashboard charts. Only aggregates: no employee can be picked out of them,
 * so reading it is not written to the audit log.
 */
public record DashboardSummaryResponse(List<DayAttendance> attendance, List<MonthPayroll> payroll) {

    /** How many were present (full or half day) on one date. */
    public record DayAttendance(LocalDate date, long present, boolean workingDay) {
    }

    /** Net pay of all payslips of one month, drafts included. */
    public record MonthPayroll(int year, int month, BigDecimal netTotal) {
    }
}
