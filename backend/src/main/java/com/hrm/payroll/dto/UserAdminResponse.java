package com.hrm.payroll.dto;

public record UserAdminResponse(
        Long id,
        String username,
        String email,
        String role,
        boolean active
) {}
