package com.hrm.payroll.dto;

import lombok.AllArgsConstructor;
import lombok.Data;

@Data
@AllArgsConstructor
public class AuthResponse {
    private String token;
    private String tokenType;
    private long expiresIn;
    private String username;
    private String role;
    /** True when the account still has the temporary password HR chose. */
    private boolean mustChangePassword;
}
