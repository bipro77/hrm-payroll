package com.hrm.payroll.service;

import com.hrm.payroll.config.LeaveRules;
import org.springframework.stereotype.Component;

import java.time.LocalDate;

/**
 * Counts working days (not weekends, not holidays) according to {@link LeaveRules}.
 *
 * This is the single place that decides what a "day of leave" is, used by the leave balance check
 * and by payroll, so the two always count the same way.
 */
@Component
public class LeaveDayCalculator {

    private final LeaveRules rules;

    public LeaveDayCalculator(LeaveRules rules) {
        this.rules = rules;
    }

    public boolean isWorkingDay(LocalDate date) {
        return !rules.weekendDays().contains(date.getDayOfWeek())
                && !rules.holidays().contains(date);
    }

    /** Working days in [start, end], both inclusive. Zero if end is before start. */
    public long workingDays(LocalDate start, LocalDate end) {
        if (end.isBefore(start)) {
            return 0;
        }
        return start.datesUntil(end.plusDays(1)).filter(this::isWorkingDay).count();
    }

    /** Working days of [start, end] that fall inside [windowStart, windowEnd]. */
    public long workingDaysWithin(LocalDate start, LocalDate end,
                                  LocalDate windowStart, LocalDate windowEnd) {
        LocalDate from = start.isAfter(windowStart) ? start : windowStart;
        LocalDate to = end.isBefore(windowEnd) ? end : windowEnd;
        return workingDays(from, to);
    }
}
