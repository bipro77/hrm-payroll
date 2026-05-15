package com.hrm.payroll.dto;

import jakarta.validation.constraints.*;
import lombok.*;

/**
 * Request body for generating a single employee's payroll.
 *
 * Why separate from BulkPayrollRequest:
 * - Single generation allows HR to pass a specific employeeId.
 * - Bulk generation operates on all active employees for a period,
 *   so no employeeId is needed there.
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class PayrollRequest {

    @NotNull(message = "Employee ID is required")
    private Long employeeId;

    @NotNull(message = "Month is required")
    @Min(value = 1,  message = "Month must be between 1 and 12")
    @Max(value = 12, message = "Month must be between 1 and 12")
    private Integer month;

    @NotNull(message = "Year is required")
    @Min(value = 2000, message = "Year must be 2000 or later")
    @Max(value = 2100, message = "Year must be 2100 or earlier")
    private Integer year;

    @Size(max = 500, message = "Remarks cannot exceed 500 characters")
    private String remarks;
}
