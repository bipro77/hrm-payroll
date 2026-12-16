package com.hrm.payroll.dto;

import java.math.BigDecimal;
import java.util.List;

/** The drafts of one month that deserve a second look before they are approved. */
public record PayrollReviewResponse(
        int month, int year, int draftsChecked, List<Item> flagged, boolean aiAvailable) {

    public record Item(Long payrollId, String employeeName, BigDecimal netSalary, List<PayrollWarning> warnings) {
    }
}
