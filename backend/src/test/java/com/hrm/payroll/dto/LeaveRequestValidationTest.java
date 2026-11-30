package com.hrm.payroll.dto;

import com.hrm.payroll.enums.LeaveType;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.ValidatorFactory;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

class LeaveRequestValidationTest {

    private static ValidatorFactory factory;
    private static Validator validator;

    @BeforeAll
    static void setUp() {
        factory = Validation.buildDefaultValidatorFactory();
        validator = factory.getValidator();
    }

    @AfterAll
    static void tearDown() {
        factory.close();
    }

    private LeaveRequest request(LocalDate start, LocalDate end) {
        return LeaveRequest.builder()
                .leaveType(LeaveType.ANNUAL)
                .startDate(start)
                .endDate(end)
                .reason("Family event")
                .build();
    }

    @Test
    void futureDatesAreValid() {
        LocalDate today = LocalDate.now();
        assertThat(validator.validate(request(today.plusDays(1), today.plusDays(3)))).isEmpty();
    }

    @Test
    void todayIsValid() {
        LocalDate today = LocalDate.now();
        assertThat(validator.validate(request(today, today))).isEmpty();
    }

    @Test
    void pastStartDateIsRejected() {
        LocalDate today = LocalDate.now();
        Set<ConstraintViolation<LeaveRequest>> violations =
                validator.validate(request(today.minusDays(5), today.plusDays(1)));

        assertThat(violations)
                .extracting(v -> v.getPropertyPath().toString())
                .containsExactly("startDate");
    }

    @Test
    void pastEndDateIsRejected() {
        LocalDate today = LocalDate.now();
        Set<ConstraintViolation<LeaveRequest>> violations =
                validator.validate(request(today.minusDays(5), today.minusDays(2)));

        assertThat(violations)
                .extracting(v -> v.getPropertyPath().toString())
                .containsExactlyInAnyOrder("startDate", "endDate");
    }
}
