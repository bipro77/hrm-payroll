package com.hrm.payroll.service;

import com.hrm.payroll.dto.PayrollResponse;

/** Lays a payslip out as a PDF document. It decides nothing about who may see it. */
public interface PayslipPdfService {

    /** A DRAFT payslip is rendered with a DRAFT watermark. */
    byte[] render(PayrollResponse payslip);
}
