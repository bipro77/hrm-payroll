package com.hrm.payroll.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.hrm.payroll.enums.PayrollStatus;
import lombok.*;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * Full payslip response — returned for single-record fetches and after generation.
 *
 * All salary components are included so the frontend can render a detailed
 * payslip breakdown without any additional API calls.
 *
 * Fields that are not always present (e.g. generatedByUsername) use
 * JsonInclude.NON_NULL so the JSON stays clean.
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
@JsonInclude(JsonInclude.Include.NON_NULL)
public class PayrollResponse {

    private Long   id;

    // ── Employee snapshot ─────────────────────────────────────────────────────
    private Long   employeeId;
    private String employeeName;
    private String employeeDepartment;
    private String employeeDesignation;
    private String employeeEmail;

    // ── Pay period ────────────────────────────────────────────────────────────
    private Integer month;
    private Integer year;

    // ── Attendance summary ────────────────────────────────────────────────────
    private Integer    workingDays;
    private BigDecimal presentDays;
    private BigDecimal unpaidLeaveDays;
    private BigDecimal absentDays;

    // ── Earnings ──────────────────────────────────────────────────────────────
    private BigDecimal basicSalary;
    private BigDecimal hra;
    private BigDecimal transportAllowance;
    private BigDecimal medicalAllowance;
    private BigDecimal grossSalary;

    // ── Deductions ────────────────────────────────────────────────────────────
    private BigDecimal pfDeduction;
    private BigDecimal professionalTax;
    private BigDecimal incomeTax;
    private BigDecimal unpaidLeaveDeduction;
    private BigDecimal absentDeduction;
    private BigDecimal totalDeductions;

    // ── Net pay ───────────────────────────────────────────────────────────────
    private BigDecimal netSalary;

    // ── Lifecycle ─────────────────────────────────────────────────────────────
    private PayrollStatus status;

    // ── Audit ─────────────────────────────────────────────────────────────────
    private Long          generatedById;
    private String        generatedByUsername;
    private LocalDateTime generatedAt;
    private String        remarks;
}
