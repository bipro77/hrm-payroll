package com.hrm.payroll.dto;

import com.hrm.payroll.entity.Role;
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
}
