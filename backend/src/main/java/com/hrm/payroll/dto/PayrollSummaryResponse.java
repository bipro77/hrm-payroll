package com.hrm.payroll.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.hrm.payroll.enums.PayrollStatus;
import lombok.*;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * Lightweight payroll response — used for list/paged views.
 *
 * Why a separate DTO:
 * - Full PayrollResponse carries 20+ fields; list pages only need a summary.
 * - Reduces payload size and avoids unnecessary field exposure in list APIs.
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
@JsonInclude(JsonInclude.Include.NON_NULL)
public class PayrollSummaryResponse {

    private Long          id;
    private Long          employeeId;
    private String        employeeName;
    private String        employeeDepartment;
    private Integer       month;
    private Integer       year;
    private BigDecimal    grossSalary;
    private BigDecimal    totalDeductions;
    private BigDecimal    netSalary;
    private PayrollStatus status;
    private LocalDateTime generatedAt;
}
