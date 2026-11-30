package com.hrm.payroll.service;

import com.hrm.payroll.dto.AttendanceRequest;
import com.hrm.payroll.dto.AttendanceResponse;
import com.hrm.payroll.dto.AttendanceSummaryResponse;
import com.hrm.payroll.enums.AttendanceStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

import java.time.LocalDate;

public interface AttendanceService {

    // Employee self-service: check in for today
    AttendanceResponse checkIn(String username);

    // Employee self-service: check out for today
    AttendanceResponse checkOut(String username);

    // Employee: view own attendance with optional filters
    Page<AttendanceResponse> getMyAttendance(
            String username,
            LocalDate from,
            LocalDate to,
            AttendanceStatus status,
            Pageable pageable
    );

    // Employee: monthly summary of own attendance
    AttendanceSummaryResponse getMySummary(String username, int year, int month);

    // HR+: view all attendance with optional date range filter
    Page<AttendanceResponse> getAllAttendance(
            LocalDate from,
            LocalDate to,
            Pageable pageable
    );

    // HR+: view a specific employee's attendance
    Page<AttendanceResponse> getEmployeeAttendance(
            Long employeeId,
            LocalDate from,
            LocalDate to,
            AttendanceStatus status,
            Pageable pageable
    );

    // HR+: monthly summary for any employee
    AttendanceSummaryResponse getEmployeeSummary(Long employeeId, int year, int month);

    // HR+: create or override an attendance record for any employee
    AttendanceResponse overrideAttendance(Long employeeId, AttendanceRequest request, String adminUsername);

    // HR+: update an existing attendance record
    AttendanceResponse updateAttendance(Long attendanceId, AttendanceRequest request, String adminUsername);

    // HR+: number of employees marked present (or half-day) today — dashboard stat
    long countPresentToday();
}
