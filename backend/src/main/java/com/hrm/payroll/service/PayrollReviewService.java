package com.hrm.payroll.service;

import com.hrm.payroll.dto.PayrollReviewResponse;

public interface PayrollReviewService {

    /** Checks the month's DRAFT payslips against fixed rules. Changes nothing. */
    PayrollReviewResponse review(int month, int year);
}
