package com.hrm.payroll.service;

import com.hrm.payroll.dto.DashboardSummaryResponse;

public interface DashboardService {

    /** Attendance for the last 7 days and net payroll for the last 6 months, ending today. */
    DashboardSummaryResponse getSummary();
}
