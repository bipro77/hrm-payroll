package com.hrm.payroll.config;

import jakarta.validation.constraints.Size;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;
import org.springframework.validation.annotation.Validated;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.Set;

/**
 * The working calendar, bound from {@code leave.*}.
 *
 * Leave balances and the unpaid-leave deduction in payroll both count only working days, so
 * weekends and public holidays inside a leave do not use up balance or reduce pay. Both read this
 * one calendar, so they can never disagree.
 *
 * Override per environment in application.properties or with environment variables such as
 * {@code LEAVE_WEEKEND_DAYS=FRIDAY,SATURDAY} and {@code LEAVE_HOLIDAYS=2026-12-16,2026-12-25}.
 * A change needs a restart and applies only to requests and payroll made afterwards; leave that
 * is already approved is never recounted.
 *
 * The application refuses to start if all seven days are weekend days, so a typo can never
 * produce a calendar with no working days. An empty weekend (a seven-day week) is allowed.
 */
@Validated
@ConfigurationProperties(prefix = "leave")
public record LeaveRules(

        /** Days that are never working days. At most six, so at least one day a week is worked. */
        @DefaultValue({"SATURDAY", "SUNDAY"})
        @Size(max = 6)
        Set<DayOfWeek> weekendDays,

        /** Public holidays (ISO dates, yyyy-MM-dd). Empty by default. */
        Set<LocalDate> holidays
) {

    public LeaveRules {
        weekendDays = weekendDays == null ? Set.of() : Set.copyOf(weekendDays);
        holidays = holidays == null ? Set.of() : Set.copyOf(holidays);
    }
}
