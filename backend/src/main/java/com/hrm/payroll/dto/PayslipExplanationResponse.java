package com.hrm.payroll.dto;

/**
 * A payslip in plain language.
 *
 * @param source AI when a model worded it, SUMMARY when the application wrote it itself
 */
public record PayslipExplanationResponse(String explanation, Source source) {

    public enum Source { AI, SUMMARY }
}
