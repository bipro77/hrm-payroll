package com.hrm.payroll.exception;

/** An employee asked for a payslip that HR has not finalised yet. */
public class PayslipNotReleasedException extends RuntimeException {

    public PayslipNotReleasedException(String message) {
        super(message);
    }
}
