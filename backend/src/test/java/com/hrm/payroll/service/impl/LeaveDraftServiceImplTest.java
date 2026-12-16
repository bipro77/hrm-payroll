package com.hrm.payroll.service.impl;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.hrm.payroll.config.LeaveRules;
import com.hrm.payroll.dto.LeaveDraftResponse;
import com.hrm.payroll.enums.LeaveType;
import com.hrm.payroll.exception.AiUnavailableException;
import com.hrm.payroll.exception.BadRequestException;
import com.hrm.payroll.service.AiTextGenerator;
import com.hrm.payroll.service.AiUsageLimiter;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.Optional;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class LeaveDraftServiceImplTest {

    private final AiTextGenerator generator = mock(AiTextGenerator.class);
    private final AiUsageLimiter limiter = mock(AiUsageLimiter.class);
    private final LeaveDraftServiceImpl service = new LeaveDraftServiceImpl(
            generator, limiter, new LeaveRules(Set.of(DayOfWeek.FRIDAY), Set.of()), new ObjectMapper());

    private final LocalDate soon = LocalDate.now().plusDays(3);

    @BeforeEach
    void setUp() {
        when(generator.isAvailable()).thenReturn(true);
        when(limiter.tryAcquire("arif")).thenReturn(true);
    }

    private void modelAnswers(String json) {
        when(generator.generateJson(anyString(), anyString())).thenReturn(Optional.of(json));
    }

    private static String json(String type, Object start, Object end) {
        return "{\"leaveType\":\"%s\",\"startDate\":\"%s\",\"endDate\":\"%s\"}"
                .formatted(type, start, end);
    }

    @Test
    void fillsTheFormAndKeepsTheReasonInTheEmployeesWords() {
        modelAnswers(json("CASUAL", soon, soon.plusDays(1)));

        LeaveDraftResponse draft = service.draft("arif", "  family event  ");

        assertThat(draft).isEqualTo(new LeaveDraftResponse(LeaveType.CASUAL, soon, soon.plusDays(1), "family event"));
        verify(generator).generateJson(contains("Weekend days: FRIDAY"), eq("family event"));
    }

    @Test
    void readsAnAnswerWrappedInAList() {
        modelAnswers("[" + json("CASUAL", soon, soon) + "]");

        assertThat(service.draft("arif", "a day off").startDate()).isEqualTo(soon);
    }

    @Test
    void aListOfSeveralAnswersIsRefused() {
        modelAnswers("[" + json("CASUAL", soon, soon) + "," + json("SICK", soon, soon) + "]");

        assertThatThrownBy(() -> service.draft("arif", "leave")).isInstanceOf(BadRequestException.class);
    }

    @Test
    void anUnknownTypeIsLeftForTheEmployee() {
        modelAnswers(json("HOLIDAY", soon, soon));

        assertThat(service.draft("arif", "a day off").leaveType()).isNull();
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "not json",
            "{}",
            "{\"startDate\":null,\"endDate\":null}",
            "{\"startDate\":\"next sunday\",\"endDate\":\"next sunday\"}",
            "{\"startDate\":\"2000-01-01\",\"endDate\":\"2000-01-02\"}",
            "{\"startDate\":\"2999-01-01\",\"endDate\":\"2999-01-02\"}"
    })
    void anAnswerTheFormCannotUseIsRefused(String answer) {
        modelAnswers(answer);

        assertThatThrownBy(() -> service.draft("arif", "leave")).isInstanceOf(BadRequestException.class);
    }

    @Test
    void anEndBeforeTheStartIsRefused() {
        modelAnswers(json("SICK", soon, soon.minusDays(1)));

        assertThatThrownBy(() -> service.draft("arif", "leave")).isInstanceOf(BadRequestException.class);
    }

    @Test
    void saysSoWhenTheModelDoesNotAnswer() {
        when(generator.generateJson(anyString(), anyString())).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.draft("arif", "leave")).isInstanceOf(AiUnavailableException.class);
    }

    @Test
    void theModelIsNotCalledOverTheLimitOrWhenSwitchedOff() {
        when(limiter.tryAcquire("arif")).thenReturn(false);
        assertThatThrownBy(() -> service.draft("arif", "leave")).isInstanceOf(AiUnavailableException.class);

        when(generator.isAvailable()).thenReturn(false);
        assertThatThrownBy(() -> service.draft("arif", "leave")).isInstanceOf(AiUnavailableException.class);

        verify(generator, never()).generateJson(anyString(), anyString());
    }
}
