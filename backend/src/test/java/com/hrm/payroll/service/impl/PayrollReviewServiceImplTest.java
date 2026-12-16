package com.hrm.payroll.service.impl;

import com.hrm.payroll.dto.PayrollReviewResponse;
import com.hrm.payroll.dto.PayrollWarning;
import com.hrm.payroll.entity.Employee;
import com.hrm.payroll.entity.Payroll;
import com.hrm.payroll.enums.PayrollStatus;
import com.hrm.payroll.exception.BadRequestException;
import com.hrm.payroll.repository.PayrollRepository;
import com.hrm.payroll.service.AiTextGenerator;
import com.hrm.payroll.service.AuditService;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class PayrollReviewServiceImplTest {

    private final PayrollRepository repository = mock(PayrollRepository.class);
    private final PayrollReviewServiceImpl service = new PayrollReviewServiceImpl(
            repository, mock(AuditService.class), mock(AiTextGenerator.class));

    private static Payroll payroll(long id, int month, int year, String basic, String net, String present, String absent) {
        return Payroll.builder()
                .id(id)
                .employee(Employee.builder().id(7L).name("Arif").build())
                .month(month).year(year)
                .basicSalary(new BigDecimal(basic))
                .netSalary(new BigDecimal(net))
                .presentDays(new BigDecimal(present))
                .absentDays(new BigDecimal(absent))
                .unpaidLeaveDays(BigDecimal.ZERO)
                .status(PayrollStatus.DRAFT)
                .build();
    }

    private PayrollReviewResponse review(int month, int year, Payroll... payrolls) {
        when(repository.findWithEmployeeBetween(anyInt(), anyInt())).thenReturn(List.of(payrolls));
        return service.review(month, year);
    }

    private static List<String> codes(PayrollReviewResponse response) {
        return response.flagged().stream().flatMap(i -> i.warnings().stream()).map(PayrollWarning::code).toList();
    }

    @Test
    void anOrdinaryDraftIsNotFlagged() {
        PayrollReviewResponse response = review(5, 2026,
                payroll(1, 4, 2026, "1000", "900", "20", "0"), payroll(2, 5, 2026, "1000", "890", "20", "1"));

        assertThat(response.draftsChecked()).isEqualTo(1);
        assertThat(response.flagged()).isEmpty();
    }

    @Test
    void flagsABigChangeAcrossTheYearBoundary() {
        PayrollReviewResponse response = review(1, 2027,
                payroll(1, 12, 2026, "1000", "1000", "20", "0"), payroll(2, 1, 2027, "1200", "1200", "20", "0"));

        assertThat(codes(response)).containsExactly("NET_PAY_CHANGED", "BASIC_SALARY_CHANGED");
        assertThat(response.flagged().getFirst().warnings().getFirst().message()).contains("20% higher");
    }

    @Test
    void flagsUnpaidDaysAndZeroPay() {
        PayrollReviewResponse response = review(5, 2026, payroll(2, 5, 2026, "1000", "0", "0", "4"));

        assertThat(codes(response)).containsExactly("ZERO_NET_PAY", "MANY_UNPAID_DAYS");
    }

    @Test
    void flagsFullPayWithoutAnyAttendance() {
        assertThat(codes(review(5, 2026, payroll(2, 5, 2026, "1000", "900", "0", "0"))))
                .containsExactly("NO_ATTENDANCE");
    }

    @Test
    void approvedPayslipsAreNotReviewed() {
        Payroll finalized = payroll(2, 5, 2026, "1000", "0", "0", "0");
        finalized.setStatus(PayrollStatus.FINALIZED);

        assertThat(review(5, 2026, finalized).draftsChecked()).isZero();
    }

    @Test
    void refusesAMonthThatDoesNotExist() {
        assertThatThrownBy(() -> service.review(13, 2026)).isInstanceOf(BadRequestException.class);
    }
}
