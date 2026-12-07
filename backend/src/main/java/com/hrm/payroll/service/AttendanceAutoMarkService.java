package com.hrm.payroll.service;

import com.hrm.payroll.dto.AutoMarkResult;

import java.time.LocalDate;

public interface AttendanceAutoMarkService {

    /**
     * Records attendance for every employee who has none on a finished working day:
     * ON_LEAVE when they have approved leave, otherwise ABSENT.
     *
     * Safe to run again for the same day. Existing records are never changed, weekends and
     * holidays are skipped, and so are employees who had not joined yet.
     *
     * @param date a day before today (today is not finished, so nobody can be called absent yet)
     */
    AutoMarkResult markMissingAttendance(LocalDate date);
}
