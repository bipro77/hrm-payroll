package com.hrm.payroll.service;

import com.hrm.payroll.dto.PayrollReviewSummaryResponse;

public interface PayrollReviewSummaryService {

    /** Words the month's flagged drafts in a few sentences. No name or amount leaves the application. */
    PayrollReviewSummaryResponse summarize(String username, int month, int year);
}
