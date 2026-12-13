package com.hrm.payroll.service.impl;

import com.hrm.payroll.dto.DashboardSummaryResponse;
import com.hrm.payroll.dto.DashboardSummaryResponse.DayAttendance;
import com.hrm.payroll.dto.DashboardSummaryResponse.MonthPayroll;
import com.hrm.payroll.repository.AttendanceRepository;
import com.hrm.payroll.repository.PayrollRepository;
import com.hrm.payroll.service.DashboardService;
import com.hrm.payroll.service.LeaveDayCalculator;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.Map;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

@Service
@RequiredArgsConstructor
public class DashboardServiceImpl implements DashboardService {

    static final int DAYS = 7;
    static final int MONTHS = 6;

    private final AttendanceRepository attendanceRepository;
    private final PayrollRepository payrollRepository;
    private final LeaveDayCalculator calendar;

    @Override
    @Transactional(readOnly = true)
    public DashboardSummaryResponse getSummary() {
        LocalDate today = LocalDate.now();
        LocalDate firstDay = today.minusDays(DAYS - 1);
        YearMonth firstMonth = YearMonth.from(today).minusMonths(MONTHS - 1);

        Map<LocalDate, Long> present = attendanceRepository.countPresentByDate(firstDay, today).stream()
                .collect(Collectors.toMap(row -> (LocalDate) row[0], row -> (Long) row[1]));

        Map<YearMonth, BigDecimal> paid = payrollRepository
                .sumNetByMonth(periodOf(firstMonth), periodOf(YearMonth.from(today))).stream()
                .collect(Collectors.toMap(
                        row -> YearMonth.of((Integer) row[0], (Integer) row[1]),
                        row -> (BigDecimal) row[2]));

        // Every day and month appears, including those with nothing recorded.
        return new DashboardSummaryResponse(
                IntStream.range(0, DAYS)
                        .mapToObj(firstDay::plusDays)
                        .map(day -> new DayAttendance(
                                day, present.getOrDefault(day, 0L), calendar.isWorkingDay(day)))
                        .toList(),
                IntStream.range(0, MONTHS)
                        .mapToObj(firstMonth::plusMonths)
                        .map(month -> new MonthPayroll(month.getYear(), month.getMonthValue(),
                                paid.getOrDefault(month, BigDecimal.ZERO)))
                        .toList());
    }

    /** A month as one number that sorts and compares across years. */
    private static int periodOf(YearMonth month) {
        return month.getYear() * 12 + month.getMonthValue();
    }
}
