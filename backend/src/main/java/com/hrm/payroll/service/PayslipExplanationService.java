package com.hrm.payroll.service;

import com.hrm.payroll.dto.PayslipExplanationResponse;

public interface PayslipExplanationService {

    /** Explains a released payslip to a caller who is allowed to read it. */
    PayslipExplanationResponse explain(Long payrollId, String username);
}
