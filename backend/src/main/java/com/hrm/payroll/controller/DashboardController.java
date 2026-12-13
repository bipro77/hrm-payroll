package com.hrm.payroll.controller;

import com.hrm.payroll.dto.DashboardSummaryResponse;
import com.hrm.payroll.service.DashboardService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/dashboard")
@RequiredArgsConstructor
public class DashboardController {

    private final DashboardService dashboardService;

    /** Company-wide totals, so HR and above only. */
    @PreAuthorize("hasAnyRole('HR_MANAGER', 'ADMIN', 'SUPER_ADMIN')")
    @GetMapping("/summary")
    public DashboardSummaryResponse getSummary() {
        return dashboardService.getSummary();
    }
}
