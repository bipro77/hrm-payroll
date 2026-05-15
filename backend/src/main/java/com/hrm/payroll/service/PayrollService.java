package com.hrm.payroll.service;

import com.hrm.payroll.dto.*;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

import java.util.List;

public interface PayrollService {

    // ── Generate ──────────────────────────────────────────────────────────────

    /**
     * Generates a payroll record for a single employee for the given month/year.
     * Throws DuplicateResourceException if a record already exists for that period.
     *
     * @param request         contains employeeId, month, year, optional remarks
     * @param generatorUsername the authenticated HR/Admin user triggering generation
     */
    PayrollResponse generatePayroll(PayrollRequest request, String generatorUsername);

    /**
     * Generates payroll for ALL employees for the given month/year in one operation.
     * Employees who already have a payroll record for the period are silently skipped.
     * Employees with no salary configured are also skipped with a warning log.
     *
     * @return list of newly generated payroll records (skipped employees not included)
     */
    List<PayrollResponse> generateBulkPayroll(BulkPayrollRequest request, String generatorUsername);

    // ── Read ──────────────────────────────────────────────────────────────────

    /**
     * Returns the authenticated employee's own payslip history (newest first).
     * Throws BadRequestException if the user has no linked employee profile.
     */
    Page<PayrollSummaryResponse> getMyPayrolls(String username, Pageable pageable);

    /**
     * Returns all payslips for a given employee.
     * Employees can only request their own; HR+ can request any employee's records.
     * Throws AccessDeniedException on ownership violation.
     */
    Page<PayrollSummaryResponse> getPayrollsByEmployee(Long employeeId, String username, Pageable pageable);

    /**
     * Returns all payroll records across employees with optional period and status filters.
     * Reserved for HR_MANAGER and above.
     */
    Page<PayrollSummaryResponse> getAllPayrolls(Integer month, Integer year, String status, Pageable pageable);

    /**
     * Returns the full payslip detail for a single record.
     * Employees can only fetch their own payslips; HR+ can fetch any.
     */
    PayrollResponse getPayrollById(Long payrollId, String username);

    // ── Update ────────────────────────────────────────────────────────────────

    /**
     * Advances payroll status along the DRAFT → FINALIZED → PAID chain.
     * Backwards transitions and re-entering the same status are rejected.
     */
    PayrollResponse updateStatus(Long payrollId, PayrollStatusUpdateRequest request, String username);

    // ── Delete ────────────────────────────────────────────────────────────────

    /**
     * Permanently deletes a payroll record.
     * Only allowed when the record is in DRAFT status.
     * Throws BadRequestException if the record is FINALIZED or PAID.
     */
    void deletePayroll(Long payrollId);
}
