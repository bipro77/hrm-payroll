package com.hrm.payroll.dto;

/**
 * One person in the org chart. Deliberately holds nothing private: no salary, email or phone,
 * because every signed-in user may read the chart.
 */
public record OrgNode(Long id, String name, String designation, String department, Long managerId) {
}
