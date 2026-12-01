package com.hrm.payroll.config;

import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.autoconfigure.context.ConfigurationPropertiesAutoConfiguration;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Configuration;

import java.time.DayOfWeek;
import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;

class LeaveRulesTest {

    @Configuration
    @EnableConfigurationProperties(LeaveRules.class)
    static class TestConfig {
    }

    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(ConfigurationPropertiesAutoConfiguration.class))
            .withUserConfiguration(TestConfig.class);

    @Test
    void withNoConfigurationTheWeekendIsSaturdayAndSundayAndThereAreNoHolidays() {
        runner.run(context -> {
            assertThat(context).hasNotFailed();
            LeaveRules rules = context.getBean(LeaveRules.class);
            assertThat(rules.weekendDays()).containsExactlyInAnyOrder(DayOfWeek.SATURDAY, DayOfWeek.SUNDAY);
            assertThat(rules.holidays()).isEmpty();
        });
    }

    @Test
    void weekendAndHolidaysCanBeSetThroughConfiguration() {
        runner.withPropertyValues(
                        "leave.weekend-days=FRIDAY,SATURDAY",
                        "leave.holidays=2026-12-16,2026-12-25")
                .run(context -> {
                    assertThat(context).hasNotFailed();
                    LeaveRules rules = context.getBean(LeaveRules.class);
                    assertThat(rules.weekendDays()).containsExactlyInAnyOrder(DayOfWeek.FRIDAY, DayOfWeek.SATURDAY);
                    assertThat(rules.holidays()).containsExactlyInAnyOrder(
                            LocalDate.of(2026, 12, 16), LocalDate.of(2026, 12, 25));
                });
    }

    @Test
    void anEmptyHolidayValueMeansNoHolidays() {
        // This is what application.properties produces when LEAVE_HOLIDAYS is not set.
        runner.withPropertyValues("leave.holidays=").run(context -> {
            assertThat(context).hasNotFailed();
            assertThat(context.getBean(LeaveRules.class).holidays()).isEmpty();
        });
    }

    @Test
    void anEmptyWeekendIsAllowedForASevenDayWeek() {
        runner.withPropertyValues("leave.weekend-days=").run(context -> {
            assertThat(context).hasNotFailed();
            assertThat(context.getBean(LeaveRules.class).weekendDays()).isEmpty();
        });
    }

    @Test
    void startupFailsWhenEveryDayIsAWeekend() {
        runner.withPropertyValues(
                        "leave.weekend-days=MONDAY,TUESDAY,WEDNESDAY,THURSDAY,FRIDAY,SATURDAY,SUNDAY")
                .run(context -> assertThat(context).hasFailed());
    }

    @Test
    void startupFailsOnAnInvalidDayName() {
        runner.withPropertyValues("leave.weekend-days=FUNDAY")
                .run(context -> assertThat(context).hasFailed());
    }

    @Test
    void startupFailsOnAnInvalidHolidayDate() {
        runner.withPropertyValues("leave.holidays=16-12-2026")
                .run(context -> assertThat(context).hasFailed());
    }
}
