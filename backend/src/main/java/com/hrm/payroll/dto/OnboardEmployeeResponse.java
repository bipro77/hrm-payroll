package com.hrm.payroll.dto;

public record OnboardEmployeeResponse(
        EmployeeDto employee,
        boolean accountCreated,
        /** False when the account was created but the invitation email could not be sent. */
        boolean invitationSent,
        String username
) {}
