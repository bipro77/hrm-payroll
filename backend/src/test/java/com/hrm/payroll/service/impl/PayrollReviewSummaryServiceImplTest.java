package com.hrm.payroll.service.impl;

import com.hrm.payroll.dto.PayrollReviewResponse;
import com.hrm.payroll.dto.PayrollWarning;
import com.hrm.payroll.exception.AiUnavailableException;
import com.hrm.payroll.exception.BadRequestException;
import com.hrm.payroll.service.AiTextGenerator;
import com.hrm.payroll.service.AiUsageLimiter;
import com.hrm.payroll.service.PayrollReviewService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class PayrollReviewSummaryServiceImplTest {

    private final PayrollReviewService reviews = mock(PayrollReviewService.class);
    private final AiTextGenerator generator = mock(AiTextGenerator.class);
    private final AiUsageLimiter limiter = mock(AiUsageLimiter.class);
    private final PayrollReviewSummaryServiceImpl service =
            new PayrollReviewSummaryServiceImpl(reviews, generator, limiter);

    @BeforeEach
    void setUp() {
        when(reviews.review(5, 2026)).thenReturn(new PayrollReviewResponse(5, 2026, 3, List.of(
                new PayrollReviewResponse.Item(4L, "Arif Hossain", new BigDecimal("48570"), List.of(
                        new PayrollWarning("NET_PAY_CHANGED", "Net pay is 40% lower ($48,570.00).",
                                "net pay is 40% lower than last month")))), true));
        when(generator.isAvailable()).thenReturn(true);
        when(limiter.tryAcquire("hr")).thenReturn(true);
    }

    private void modelAnswers(String answer) {
        when(generator.generate(anyString(), anyString())).thenReturn(Optional.of(answer));
    }

    @Test
    void sendsNoNameOrAmountAndPutsTheNameBack() {
        modelAnswers("Check Employee A first: net pay is 40% lower.");

        assertThat(service.summarize("hr", 5, 2026).summary())
                .isEqualTo("Check Arif Hossain first: net pay is 40% lower.");
        ArgumentCaptor<String> facts = ArgumentCaptor.forClass(String.class);
        verify(generator).generate(anyString(), facts.capture());
        assertThat(facts.getValue()).contains("Employee A: net pay is 40% lower")
                .doesNotContain("Arif").doesNotContain("48").doesNotContain("$");
    }

    @ParameterizedTest
    @ValueSource(strings = {"Employee A lost 55% of pay.", "Check Employee B first."})
    void rejectsAnInventedNumberOrPerson(String answer) {
        modelAnswers(answer);

        assertThatThrownBy(() -> service.summarize("hr", 5, 2026)).isInstanceOf(AiUnavailableException.class);
    }

    @Test
    void nothingIsSentOverTheLimit() {
        when(limiter.tryAcquire("hr")).thenReturn(false);

        assertThatThrownBy(() -> service.summarize("hr", 5, 2026)).isInstanceOf(AiUnavailableException.class);
        verify(generator, never()).generate(anyString(), anyString());
    }

    @Test
    void thereIsNothingToSummariseWithoutFlags() {
        when(reviews.review(6, 2026)).thenReturn(new PayrollReviewResponse(6, 2026, 3, List.of(), true));

        assertThatThrownBy(() -> service.summarize("hr", 6, 2026)).isInstanceOf(BadRequestException.class);
    }
}
