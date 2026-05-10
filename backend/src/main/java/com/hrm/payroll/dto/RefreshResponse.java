package com.hrm.payroll.dto;

import lombok.AllArgsConstructor;
import lombok.Data;

@Data
@AllArgsConstructor
public class RefreshResponse {
    private String token;
    private String tokenType;
    private long expiresIn;
}
