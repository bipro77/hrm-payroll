package com.hrm.payroll.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import jakarta.validation.constraints.*;
import lombok.*;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * DTO for transferring Employee data.
 *
 * Used for:
 * - API request/response
 * - Validation layer
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
@JsonInclude(JsonInclude.Include.NON_NULL)
public class EmployeeDto {

    private Long id;

    @NotBlank(message = "Name is required")
    @Size(max = 100, message = "Name cannot exceed 100 characters")
    private String name;

    @NotBlank(message = "Email is required")
    @Email(message = "Invalid email")
    @Size(max = 150, message = "Email too long")
    private String email;

    @Size(max = 50)
    private String department;

    @Size(max = 50)
    private String designation;

    @Positive(message = "Salary must be positive")
    private BigDecimal salary;

    /** First day of employment. Optional on create (defaults to today). */
    private LocalDate joiningDate;

    /** Id of the employee this one reports to. Leave out for nobody. */
    private Long managerId;

    /** Response only: whether a login account is linked to this employee. */
    private Boolean hasAccount;

    /** Response only: the account exists but its owner has not chosen a password yet. */
    private Boolean invitationPending;
}