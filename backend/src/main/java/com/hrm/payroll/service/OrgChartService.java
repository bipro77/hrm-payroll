package com.hrm.payroll.service;

import com.hrm.payroll.dto.OrgNode;

import java.util.List;

public interface OrgChartService {

    /** Every employee and who they report to, as a flat list the browser turns into a tree. */
    List<OrgNode> getChart();
}
