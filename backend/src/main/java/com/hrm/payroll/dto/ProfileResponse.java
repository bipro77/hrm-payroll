package com.hrm.payroll.dto;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * The signed-in user's own account and, when one is linked, employee record.
 *
 * @param employee null for an account with no employee record
 */
public record ProfileResponse(String username, String email, String role, Employment employee) {

    public record Employment(String name, String department, String designation,
                             LocalDate joiningDate, BigDecimal salary, ContactDetails contact) {
    }
}
