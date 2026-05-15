package com.hrm.payroll.dto;

import jakarta.validation.constraints.*;
import lombok.*;

/**
 * Request body for bulk payroll generation — generates for ALL employees
 * for the specified month and year in a single operation.
 *
 * Employees who already have a payroll record for the period are silently
 * skipped to prevent duplicates. The response includes only the newly
 * generated records.
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class BulkPayrollRequest {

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
