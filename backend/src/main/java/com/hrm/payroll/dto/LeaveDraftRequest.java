package com.hrm.payroll.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** A leave request in the employee's own words. */
public record LeaveDraftRequest(
        @NotBlank(message = "Describe the leave you need")
        @Size(max = 300, message = "Description cannot exceed 300 characters")
        String text) {
}
