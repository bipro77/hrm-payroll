package com.hrm.payroll.service.impl;

import com.hrm.payroll.service.AttendanceAutoMarkService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.LocalDate;

/**
 * Runs {@link AttendanceAutoMarkService} every night for the day that just ended, and once at
 * startup for the last few days, so a night when the application was down is made up for.
 *
 * Both are safe to repeat. Run a single application instance, or add a distributed lock, if you
 * scale out: two instances at once would race on the same insert.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class AttendanceAutoMarkScheduler {

    private final AttendanceAutoMarkService autoMarkService;

    @Value("${attendance.auto-absent.enabled:true}")
    private boolean enabled;

    @Value("${attendance.auto-absent.catch-up-days:7}")
    private int catchUpDays;

    @Scheduled(cron = "${attendance.auto-absent.cron:0 30 0 * * *}",
               zone = "${attendance.auto-absent.zone:}")
    public void markYesterday() {
        if (enabled) {
            run(LocalDate.now().minusDays(1));
        }
    }

    @EventListener(ApplicationReadyEvent.class)
    public void catchUp() {
        if (!enabled) {
            return;
        }
        for (int back = catchUpDays; back >= 1; back--) {
            run(LocalDate.now().minusDays(back));
        }
    }

    private void run(LocalDate date) {
        try {
            autoMarkService.markMissingAttendance(date);
        } catch (RuntimeException failure) {
            // One bad day must not stop the others or the application.
            log.error("Auto-marking attendance for {} failed: {}", date, failure.getMessage(), failure);
        }
    }
}
