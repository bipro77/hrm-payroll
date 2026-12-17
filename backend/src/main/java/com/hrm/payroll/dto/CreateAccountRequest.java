package com.hrm.payroll.dto;

import com.hrm.payroll.entity.Role;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** Optional body for creating a login account for an existing employee. */
@Getter
@Setter
@NoArgsConstructor
public class CreateAccountRequest {

    /** Role of the new account. Defaults to EMPLOYEE. */
    private Role role;

    /** The password HR chooses for the account; the employee must replace it at the first sign-in. */
    @Size(min = 8, max = 72, message = PasswordRules.LENGTH_MESSAGE)
    @Pattern(regexp = PasswordRules.COMPLEXITY_REGEX, message = PasswordRules.COMPLEXITY_MESSAGE)
    private String temporaryPassword;
}
