package com.hrm.payroll.dto;

import com.hrm.payroll.entity.Role;
import jakarta.validation.constraints.*;
import lombok.*;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * Adds an employee and, optionally, a login account for them in one step.
 * The account's username is the employee's email address.
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class OnboardEmployeeRequest {

    @NotBlank(message = "Name is required")
    @Size(max = 100, message = "Name cannot exceed 100 characters")
    private String name;

    @NotBlank(message = "Email is required")
    @Email(message = "Invalid email")
    @Size(max = 100, message = "Email cannot exceed 100 characters (it is also the login name)")
    private String email;

    @Size(max = 50)
    private String department;

    @Size(max = 50)
    private String designation;

    @Positive(message = "Salary must be positive")
    private BigDecimal salary;

    /** First day of employment. Defaults to today. */
    private LocalDate joiningDate;

    /** Id of the employee the new person reports to. Optional. */
    private Long managerId;

    /** When true, a login account is created with the temporary password below. */
    private boolean createAccount;

    /** Role of the new account. Defaults to EMPLOYEE. Ignored when createAccount is false. */
    private Role role;

    /**
     * The password HR chooses for a new account. Required when createAccount is true. The employee
     * must replace it at the first sign-in. It is never stored in clear text or written to a log.
     */
    @Size(min = 8, max = 72, message = PasswordRules.LENGTH_MESSAGE)
    @Pattern(regexp = PasswordRules.COMPLEXITY_REGEX, message = PasswordRules.COMPLEXITY_MESSAGE)
    private String temporaryPassword;
}
