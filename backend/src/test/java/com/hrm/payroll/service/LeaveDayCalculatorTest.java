package com.hrm.payroll.service;

import com.hrm.payroll.config.LeaveRules;
import org.junit.jupiter.api.Test;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

/** October 2026: 1 Oct is a Thursday, 3-4 Oct and 10-11 Oct are weekends. */
class LeaveDayCalculatorTest {

    private static final Set<DayOfWeek> SAT_SUN = Set.of(DayOfWeek.SATURDAY, DayOfWeek.SUNDAY);

    private static LocalDate oct(int day) {
        return LocalDate.of(2026, 10, day);
    }

    private static LeaveDayCalculator calculator(Set<DayOfWeek> weekend, Set<LocalDate> holidays) {
        return new LeaveDayCalculator(new LeaveRules(weekend, holidays));
    }

    @Test
    void weekendsAreNotWorkingDays() {
        LeaveDayCalculator calc = calculator(SAT_SUN, Set.of());

        assertThat(calc.isWorkingDay(oct(2))).isTrue();   // Friday
        assertThat(calc.isWorkingDay(oct(3))).isFalse();  // Saturday
        assertThat(calc.isWorkingDay(oct(4))).isFalse();  // Sunday
        assertThat(calc.isWorkingDay(oct(5))).isTrue();   // Monday
    }

    @Test
    void theWeekendIsConfigurable() {
        LeaveDayCalculator calc = calculator(Set.of(DayOfWeek.FRIDAY, DayOfWeek.SATURDAY), Set.of());

        assertThat(calc.isWorkingDay(oct(2))).isFalse();  // Friday
        assertThat(calc.isWorkingDay(oct(3))).isFalse();  // Saturday
        assertThat(calc.isWorkingDay(oct(4))).isTrue();   // Sunday
    }

    @Test
    void holidaysAreNotWorkingDays() {
        LeaveDayCalculator calc = calculator(SAT_SUN, Set.of(oct(1)));

        assertThat(calc.isWorkingDay(oct(1))).isFalse();
        assertThat(calc.isWorkingDay(oct(2))).isTrue();
    }

    @Test
    void aHolidayOnAWeekendIsNotCountedTwice() {
        LeaveDayCalculator calc = calculator(SAT_SUN, Set.of(oct(3)));

        // Mon 28 Sep to Mon 5 Oct: 28,29,30 Sep, 1,2 Oct and 5 Oct = 6 working days.
        assertThat(calc.workingDays(LocalDate.of(2026, 9, 28), oct(5))).isEqualTo(6);
    }

    @Test
    void countsWorkingDaysInAnInclusiveRange() {
        LeaveDayCalculator calc = calculator(SAT_SUN, Set.of());

        assertThat(calc.workingDays(oct(1), oct(2))).isEqualTo(2);    // Thu-Fri
        assertThat(calc.workingDays(oct(2), oct(5))).isEqualTo(2);    // Fri-Mon
        assertThat(calc.workingDays(oct(1), oct(31))).isEqualTo(22);  // the whole month
        assertThat(calc.workingDays(oct(5), oct(5))).isEqualTo(1);    // a single working day
    }

    @Test
    void aRangeOfOnlyWeekendDaysHasNoWorkingDays() {
        assertThat(calculator(SAT_SUN, Set.of()).workingDays(oct(3), oct(4))).isZero();
    }

    @Test
    void aRangeThatEndsBeforeItStartsHasNoWorkingDays() {
        assertThat(calculator(SAT_SUN, Set.of()).workingDays(oct(5), oct(1))).isZero();
    }

    @Test
    void anEmptyWeekendMeansEveryDayIsWorked() {
        assertThat(calculator(Set.of(), Set.of()).workingDays(oct(1), oct(31))).isEqualTo(31);
    }

    @Test
    void rangeIsClampedToTheWindow() {
        LeaveDayCalculator calc = calculator(SAT_SUN, Set.of());

        // Thu 29 Oct to Mon 2 Nov, looking only at October: Thu 29 and Fri 30.
        assertThat(calc.workingDaysWithin(oct(29), LocalDate.of(2026, 11, 2), oct(1), oct(31)))
                .isEqualTo(2);
    }

    @Test
    void rangeOutsideTheWindowCountsNothing() {
        LeaveDayCalculator calc = calculator(SAT_SUN, Set.of());

        assertThat(calc.workingDaysWithin(LocalDate.of(2026, 11, 2), LocalDate.of(2026, 11, 6),
                oct(1), oct(31))).isZero();
    }
}
