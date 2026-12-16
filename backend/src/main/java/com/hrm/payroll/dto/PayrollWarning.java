package com.hrm.payroll.dto;

import com.fasterxml.jackson.annotation.JsonIgnore;

/**
 * One thing worth checking on a payslip. The code is stable and the message is for people.
 * The anonymous fact says the same without any amount, and is the only part an AI may be told.
 */
public record PayrollWarning(String code, String message, @JsonIgnore String anonymousFact) {
}
