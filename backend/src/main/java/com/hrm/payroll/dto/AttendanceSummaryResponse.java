package com.hrm.payroll.dto;

import lombok.*;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class AttendanceSummaryResponse {

    private Long employeeId;
    private String employeeName;
    private int year;
    private int month;
    private long totalWorkingDays;
    private long presentDays;
    private long absentDays;
    private long halfDays;
    private long onLeaveDays;
    private long holidayDays;
    private double totalHoursWorked;
}
