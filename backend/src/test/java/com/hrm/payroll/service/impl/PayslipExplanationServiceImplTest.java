package com.hrm.payroll.service.impl;

import com.hrm.payroll.config.AiProperties;
import com.hrm.payroll.dto.PayrollResponse;
import com.hrm.payroll.dto.PayslipExplanationResponse;
import com.hrm.payroll.dto.PayslipExplanationResponse.Source;
import com.hrm.payroll.entity.Payroll;
import com.hrm.payroll.enums.PayrollStatus;
import com.hrm.payroll.exception.PayslipNotReleasedException;
import com.hrm.payroll.repository.PayrollRepository;
import com.hrm.payroll.service.AiTextGenerator;
import com.hrm.payroll.service.AiUsageLimiter;
import com.hrm.payroll.service.PayrollService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import org.springframework.security.access.AccessDeniedException;

import java.math.BigDecimal;
import java.time.Duration;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.startsWith;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class PayslipExplanationServiceImplTest {

    private final PayrollService payrollService = mock(PayrollService.class);
    private final PayrollRepository repository = mock(PayrollRepository.class);
    private final AiTextGenerator generator = mock(AiTextGenerator.class);
    private final StringRedisTemplate redis = mock(StringRedisTemplate.class);
    @SuppressWarnings("unchecked")
    private final ValueOperations<String, String> values = mock(ValueOperations.class);

    private final AiProperties properties = new AiProperties(
            true, "test-key", "test-model", "http://unused", Duration.ofSeconds(1), 2, 100);
    private final PayslipExplanationServiceImpl service =
            new PayslipExplanationServiceImpl(
            payrollService, repository, generator, new AiUsageLimiter(redis, properties), redis);

    @BeforeEach
    void setUp() {
        when(redis.opsForValue()).thenReturn(values);
        when(values.increment(anyString())).thenReturn(1L);
        when(generator.isAvailable()).thenReturn(true);
        when(generator.modelId()).thenReturn("test-model");
        when(payrollService.getPayrollById(1L, "arif")).thenReturn(payslip(PayrollStatus.PAID));
        when(repository.findByEmployee_IdAndMonthAndYear(7L, 12, 2025)).thenReturn(Optional.empty());
    }

    private static BigDecimal amount(String value) {
        return new BigDecimal(value);
    }

    private static PayrollResponse payslip(PayrollStatus status) {
        return PayrollResponse.builder()
                .id(1L).employeeId(7L).employeeName("Arif Hossain").employeeEmail("arif@demo.example.test")
                .remarks("private note").month(1).year(2026).status(status)
                .grossSalary(amount("1550.00")).totalDeductions(amount("300.00")).netSalary(amount("1250.00"))
                .pfDeduction(amount("120.00")).professionalTax(amount("50.00")).incomeTax(amount("80.00"))
                .unpaidLeaveDays(amount("1.0")).unpaidLeaveDeduction(amount("50.00"))
                .absentDays(amount("0.0")).absentDeduction(amount("0.00"))
                .build();
    }

    @Test
    void withoutAModelTheApplicationWordsThePayslipItself() {
        when(generator.isAvailable()).thenReturn(false);

        PayslipExplanationResponse response = service.explain(1L, "arif");

        assertThat(response.source()).isEqualTo(Source.SUMMARY);
        assertThat(response.explanation())
                .contains("January 2026", "$1,250.00", "unpaid leave $50.00 (1 day)",
                        "no released payslip for December 2025")
                .doesNotContain("absence");
        verifyNoInteractions(redis);
    }

    @Test
    void theChangeSinceLastMonthIsCalculatedHere() {
        when(generator.isAvailable()).thenReturn(false);
        Payroll previous = Payroll.builder().status(PayrollStatus.PAID)
                .grossSalary(amount("1550.00")).netSalary(amount("1300.00"))
                .pfDeduction(amount("120.00")).professionalTax(amount("50.00")).incomeTax(amount("80.00"))
                .unpaidLeaveDeduction(amount("0.00")).absentDeduction(amount("0.00"))
                .build();
        when(repository.findByEmployee_IdAndMonthAndYear(7L, 12, 2025)).thenReturn(Optional.of(previous));

        assertThat(service.explain(1L, "arif").explanation())
                .contains("$50.00 lower than in December 2025", "unpaid leave deduction up by $50.00");

        previous.setStatus(PayrollStatus.DRAFT);
        assertThat(service.explain(1L, "arif").explanation()).contains("no released payslip");
    }

    @Test
    void theModelGetsFiguresOnlyAndItsAnswerIsCached() {
        when(generator.generate(anyString(), anyString())).thenReturn(Optional.of("You take home $1,250."));

        PayslipExplanationResponse response = service.explain(1L, "arif");

        assertThat(response).isEqualTo(new PayslipExplanationResponse("You take home $1,250.", Source.AI));
        ArgumentCaptor<String> sent = ArgumentCaptor.forClass(String.class);
        verify(generator).generate(eq(PayslipExplanationServiceImpl.INSTRUCTION), sent.capture());
        assertThat(sent.getValue()).doesNotContain("Arif", "@", "private note");
        verify(values).set(startsWith("ai:payslip:1:"), eq("You take home $1,250."), any(Duration.class));
    }

    @Test
    void aCachedAnswerCostsNothing() {
        when(values.get(startsWith("ai:payslip:1:"))).thenReturn("Cached.");

        assertThat(service.explain(1L, "arif").explanation()).isEqualTo("Cached.");

        verify(generator, never()).generate(anyString(), anyString());
        verify(values, never()).increment(anyString());
    }

    @Test
    void anInventedAmountIsDiscarded() {
        when(generator.generate(anyString(), anyString())).thenReturn(Optional.of("You take home $9,999.00."));

        assertThat(service.explain(1L, "arif").source()).isEqualTo(Source.SUMMARY);
        verify(values, never()).set(anyString(), anyString(), any(Duration.class));
    }

    @Test
    void aFailedCallFallsBackToTheSummary() {
        when(generator.generate(anyString(), anyString())).thenReturn(Optional.empty());

        assertThat(service.explain(1L, "arif").source()).isEqualTo(Source.SUMMARY);
    }

    @Test
    void overTheLimitTheModelIsNotCalled() {
        when(values.increment(startsWith("ai:limit:user:arif:"))).thenReturn(3L);

        assertThat(service.explain(1L, "arif").source()).isEqualTo(Source.SUMMARY);

        verify(generator, never()).generate(anyString(), anyString());
    }

    @Test
    void aDraftIsNotExplained() {
        when(payrollService.getPayrollById(1L, "hr")).thenReturn(payslip(PayrollStatus.DRAFT));

        assertThatThrownBy(() -> service.explain(1L, "hr")).isInstanceOf(PayslipNotReleasedException.class);
        verify(generator, never()).generate(anyString(), anyString());
    }

    @Test
    void someoneElsesPayslipIsRefusedBeforeAnythingElse() {
        when(payrollService.getPayrollById(2L, "arif")).thenThrow(new AccessDeniedException("no"));

        assertThatThrownBy(() -> service.explain(2L, "arif")).isInstanceOf(AccessDeniedException.class);
        verifyNoInteractions(repository, generator, redis);
    }
}
