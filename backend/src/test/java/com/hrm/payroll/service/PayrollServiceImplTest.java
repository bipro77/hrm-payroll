package com.hrm.payroll.service;

import com.hrm.payroll.config.LeaveRules;
import com.hrm.payroll.config.PayrollRates;
import com.hrm.payroll.dto.PayrollRequest;
import com.hrm.payroll.dto.PayrollResponse;
import com.hrm.payroll.entity.Employee;
import com.hrm.payroll.entity.Leave;
import com.hrm.payroll.entity.Payroll;
import com.hrm.payroll.entity.Role;
import com.hrm.payroll.entity.User;
import com.hrm.payroll.enums.AuditAction;
import com.hrm.payroll.enums.NotificationType;
import com.hrm.payroll.enums.PayrollStatus;
import com.hrm.payroll.dto.PayrollStatusUpdateRequest;
import com.hrm.payroll.service.NotificationService;
import com.hrm.payroll.exception.BadRequestException;
import com.hrm.payroll.exception.DuplicateResourceException;
import com.hrm.payroll.exception.PayslipNotReleasedException;
import com.hrm.payroll.repository.AttendanceRepository;
import com.hrm.payroll.repository.EmployeeRepository;
import com.hrm.payroll.repository.LeaveRepository;
import com.hrm.payroll.repository.PayrollRepository;
import com.hrm.payroll.repository.UserRepository;
import com.hrm.payroll.service.impl.PayrollServiceImpl;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * October 2026 has 22 working days (Mon-Fri). With a basic salary of 50,000 and the default
 * rates the expected figures are:
 *   HRA 20,000.00  transport 5,000.00  medical 2,500.00  -> gross 77,500.00
 *   PF 6,000.00  professional tax 200.00  income tax 3,875.00 (5 % of gross)
 */
class PayrollServiceImplTest {

    private static final PayrollRates DEFAULT_RATES = new PayrollRates(
            new BigDecimal("0.40"), new BigDecimal("0.10"), new BigDecimal("0.05"),
            new BigDecimal("0.12"), new BigDecimal("0.05"), new BigDecimal("200.00"));

    private static final LeaveRules SAT_SUN = new LeaveRules(
            Set.of(DayOfWeek.SATURDAY, DayOfWeek.SUNDAY), Set.of());

    private final PayrollRepository payrollRepository = mock(PayrollRepository.class);
    private final EmployeeRepository employeeRepository = mock(EmployeeRepository.class);
    private final UserRepository userRepository = mock(UserRepository.class);
    private final AttendanceRepository attendanceRepository = mock(AttendanceRepository.class);
    private final LeaveRepository leaveRepository = mock(LeaveRepository.class);
    private final AuditService auditService = mock(AuditService.class);
    private final NotificationService notifications = mock(NotificationService.class);

    private Employee employee;
    private User hr;

    @BeforeEach
    void setUp() {
        employee = Employee.builder()
                .id(7L).name("Test Employee").email("t@example.com")
                .department("IT").designation("Dev").salary(new BigDecimal("50000")).build();
        hr = User.builder().id(2L).username("hr").role(Role.HR_MANAGER).active(true).build();

        when(employeeRepository.findById(7L)).thenReturn(Optional.of(employee));
        when(userRepository.findByUsername("hr")).thenReturn(Optional.of(hr));
        when(payrollRepository.save(any(Payroll.class))).thenAnswer(inv -> inv.getArgument(0));
    }

    private PayrollServiceImpl serviceWith(PayrollRates rates) {
        return new PayrollServiceImpl(payrollRepository, employeeRepository, userRepository,
                attendanceRepository, leaveRepository, auditService, rates,
                new LeaveDayCalculator(SAT_SUN), notifications);
    }

    private PayrollRequest october() {
        PayrollRequest request = new PayrollRequest();
        request.setEmployeeId(7L);
        request.setMonth(10);
        request.setYear(2026);
        return request;
    }

    @Test
    void defaultRatesProduceTheOriginalHardcodedFigures() {
        PayrollResponse result = serviceWith(DEFAULT_RATES).generatePayroll(october(), "hr");

        assertThat(result.getWorkingDays()).isEqualTo(22);
        assertThat(result.getBasicSalary()).isEqualByComparingTo("50000.00");
        assertThat(result.getHra()).isEqualByComparingTo("20000.00");
        assertThat(result.getTransportAllowance()).isEqualByComparingTo("5000.00");
        assertThat(result.getMedicalAllowance()).isEqualByComparingTo("2500.00");
        assertThat(result.getGrossSalary()).isEqualByComparingTo("77500.00");
        assertThat(result.getPfDeduction()).isEqualByComparingTo("6000.00");
        assertThat(result.getProfessionalTax()).isEqualByComparingTo("200.00");
        assertThat(result.getIncomeTax()).isEqualByComparingTo("3875.00");
        assertThat(result.getTotalDeductions()).isEqualByComparingTo("10075.00");
        assertThat(result.getNetSalary()).isEqualByComparingTo("67425.00");
    }

    @Test
    void changedRatesChangeTheCalculation() {
        PayrollRates custom = new PayrollRates(
                new BigDecimal("0.50"), new BigDecimal("0.10"), new BigDecimal("0.05"),
                new BigDecimal("0.10"), new BigDecimal("0.00"), new BigDecimal("0.00"));

        PayrollResponse result = serviceWith(custom).generatePayroll(october(), "hr");

        assertThat(result.getHra()).isEqualByComparingTo("25000.00");
        assertThat(result.getGrossSalary()).isEqualByComparingTo("82500.00");
        assertThat(result.getPfDeduction()).isEqualByComparingTo("5000.00");
        assertThat(result.getProfessionalTax()).isEqualByComparingTo("0.00");
        assertThat(result.getIncomeTax()).isEqualByComparingTo("0.00");
        assertThat(result.getNetSalary()).isEqualByComparingTo("77500.00");
    }

    @Test
    void unpaidLeaveReducesNetPayByThePerDayShare() {
        Leave unpaid = Leave.builder()
                .startDate(LocalDate.of(2026, 10, 5)).endDate(LocalDate.of(2026, 10, 6)).build();
        when(leaveRepository.findApprovedUnpaidLeavesOverlappingMonth(
                eq(7L), any(LocalDate.class), any(LocalDate.class))).thenReturn(List.of(unpaid));

        PayrollResponse result = serviceWith(DEFAULT_RATES).generatePayroll(october(), "hr");

        // 50,000 / 22 working days = 2,272.73 per day, for 2 days
        assertThat(result.getUnpaidLeaveDeduction()).isEqualByComparingTo("4545.46");
        assertThat(result.getTotalDeductions()).isEqualByComparingTo("14620.46");
        assertThat(result.getNetSalary()).isEqualByComparingTo("62879.54");
    }

    @Test
    void weekendInsideUnpaidLeaveIsNotDeducted() {
        // Fri 9 Oct to Mon 12 Oct 2026: four calendar days, two working days.
        Leave unpaid = Leave.builder()
                .startDate(LocalDate.of(2026, 10, 9)).endDate(LocalDate.of(2026, 10, 12)).build();
        when(leaveRepository.findApprovedUnpaidLeavesOverlappingMonth(
                eq(7L), any(LocalDate.class), any(LocalDate.class))).thenReturn(List.of(unpaid));

        PayrollResponse result = serviceWith(DEFAULT_RATES).generatePayroll(october(), "hr");

        assertThat(result.getUnpaidLeaveDeduction()).isEqualByComparingTo("4545.46");
    }

    @Test
    void unpaidLeaveCrossingTheMonthEndOnlyCountsWorkingDaysInsideTheMonth() {
        // Thu 29 Oct to Mon 2 Nov 2026: inside October only Thu 29 and Fri 30 are working days.
        Leave unpaid = Leave.builder()
                .startDate(LocalDate.of(2026, 10, 29)).endDate(LocalDate.of(2026, 11, 2)).build();
        when(leaveRepository.findApprovedUnpaidLeavesOverlappingMonth(
                eq(7L), any(LocalDate.class), any(LocalDate.class))).thenReturn(List.of(unpaid));

        PayrollResponse result = serviceWith(DEFAULT_RATES).generatePayroll(october(), "hr");

        assertThat(result.getUnpaidLeaveDeduction()).isEqualByComparingTo("4545.46");
    }

    // ── absent days ──────────────────────────────────────────────────────────

    private void absentOn(LocalDate... dates) {
        when(attendanceRepository.findAbsentDates(eq(7L), any(LocalDate.class), any(LocalDate.class)))
                .thenReturn(List.of(dates));
    }

    @Test
    void everyAbsentWorkingDayCostsAPerDayShare() {
        absentOn(LocalDate.of(2026, 10, 5), LocalDate.of(2026, 10, 6), LocalDate.of(2026, 10, 7));

        PayrollResponse result = serviceWith(DEFAULT_RATES).generatePayroll(october(), "hr");

        // 50,000 / 22 = 2,272.73 per day, for 3 days
        assertThat(result.getAbsentDays()).isEqualByComparingTo("3.0");
        assertThat(result.getAbsentDeduction()).isEqualByComparingTo("6818.19");
        assertThat(result.getTotalDeductions()).isEqualByComparingTo("16893.19");
        assertThat(result.getNetSalary()).isEqualByComparingTo("60606.81");
    }

    @Test
    void noAbsentDaysMeansNoAbsentDeduction() {
        PayrollResponse result = serviceWith(DEFAULT_RATES).generatePayroll(october(), "hr");

        assertThat(result.getAbsentDays()).isEqualByComparingTo("0");
        assertThat(result.getAbsentDeduction()).isEqualByComparingTo("0.00");
        assertThat(result.getTotalDeductions()).isEqualByComparingTo("10075.00");
    }

    @Test
    void anAbsentMarkOnAWeekendIsNotDeducted() {
        // Sat 3 and Sun 4 Oct 2026 are not working days, so they were never paid for separately.
        absentOn(LocalDate.of(2026, 10, 3), LocalDate.of(2026, 10, 4));

        PayrollResponse result = serviceWith(DEFAULT_RATES).generatePayroll(october(), "hr");

        assertThat(result.getAbsentDays()).isEqualByComparingTo("0");
        assertThat(result.getAbsentDeduction()).isEqualByComparingTo("0.00");
    }

    @Test
    void anAbsentDayInsideApprovedUnpaidLeaveIsDeductedOnlyOnce() {
        Leave unpaid = Leave.builder()
                .startDate(LocalDate.of(2026, 10, 5)).endDate(LocalDate.of(2026, 10, 6)).build();
        when(leaveRepository.findApprovedUnpaidLeavesOverlappingMonth(
                eq(7L), any(LocalDate.class), any(LocalDate.class))).thenReturn(List.of(unpaid));
        // Mon 5 is inside the unpaid leave, Wed 7 is not.
        absentOn(LocalDate.of(2026, 10, 5), LocalDate.of(2026, 10, 7));

        PayrollResponse result = serviceWith(DEFAULT_RATES).generatePayroll(october(), "hr");

        assertThat(result.getUnpaidLeaveDeduction()).isEqualByComparingTo("4545.46");
        assertThat(result.getAbsentDays()).isEqualByComparingTo("1.0");
        assertThat(result.getAbsentDeduction()).isEqualByComparingTo("2272.73");
    }

    @Test
    void anAbsentHolidayIsNotDeducted() {
        LeaveRules withHoliday = new LeaveRules(
                Set.of(DayOfWeek.SATURDAY, DayOfWeek.SUNDAY), Set.of(LocalDate.of(2026, 10, 1)));
        PayrollServiceImpl service = new PayrollServiceImpl(payrollRepository, employeeRepository,
                userRepository, attendanceRepository, leaveRepository, auditService, DEFAULT_RATES,
                new LeaveDayCalculator(withHoliday), notifications);
        absentOn(LocalDate.of(2026, 10, 1));

        assertThat(service.generatePayroll(october(), "hr").getAbsentDays()).isEqualByComparingTo("0");
    }

    @Test
    void aMonthOfAbsenceCannotPushNetPayBelowZero() {
        LocalDate[] everyWorkingDay = java.util.stream.Stream.iterate(
                        LocalDate.of(2026, 10, 1), d -> d.plusDays(1)).limit(31)
                .filter(d -> d.getDayOfWeek() != DayOfWeek.SATURDAY && d.getDayOfWeek() != DayOfWeek.SUNDAY)
                .toArray(LocalDate[]::new);
        absentOn(everyWorkingDay);

        PayrollResponse result = serviceWith(DEFAULT_RATES).generatePayroll(october(), "hr");

        assertThat(result.getAbsentDays()).isEqualByComparingTo("22");
        assertThat(result.getAbsentDeduction()).isEqualByComparingTo("50000.00");
        assertThat(result.getNetSalary()).isGreaterThanOrEqualTo(BigDecimal.ZERO);
    }

    @Test
    void holidaysAreLeftOutOfTheWorkingDayDivisor() {
        LeaveRules withHoliday = new LeaveRules(
                Set.of(DayOfWeek.SATURDAY, DayOfWeek.SUNDAY), Set.of(LocalDate.of(2026, 10, 1)));
        PayrollServiceImpl service = new PayrollServiceImpl(payrollRepository, employeeRepository,
                userRepository, attendanceRepository, leaveRepository, auditService, DEFAULT_RATES,
                new LeaveDayCalculator(withHoliday), notifications);

        // Thu 1 Oct 2026 is a holiday, so October has 21 working days instead of 22.
        assertThat(service.generatePayroll(october(), "hr").getWorkingDays()).isEqualTo(21);
    }

    @Test
    void generatedPayrollStartsAsDraftAndIsAudited() {
        PayrollResponse result = serviceWith(DEFAULT_RATES).generatePayroll(october(), "hr");

        assertThat(result.getStatus()).isEqualTo(PayrollStatus.DRAFT);
        verify(auditService).record(eq(AuditAction.PAYROLL_GENERATED), eq("PAYROLL"), any(),
                eq("employeeId=7 period=" + monthLabel()));
    }

    @Test
    void duplicatePayrollForTheSamePeriodIsRejected() {
        when(payrollRepository.existsByEmployee_IdAndMonthAndYear(7L, 10, 2026)).thenReturn(true);

        assertThatThrownBy(() -> serviceWith(DEFAULT_RATES).generatePayroll(october(), "hr"))
                .isInstanceOf(DuplicateResourceException.class);
        verify(payrollRepository, never()).save(any());
    }

    @Test
    void employeeWithoutASalaryIsRejected() {
        employee.setSalary(BigDecimal.ZERO);

        assertThatThrownBy(() -> serviceWith(DEFAULT_RATES).generatePayroll(october(), "hr"))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("no valid salary");
        verify(auditService, never()).record(any(), any(), any(), any());
    }

    @Test
    void onlyDraftPayrollCanBeDeleted() {
        Payroll finalized = Payroll.builder()
                .id(5L).employee(employee).month(10).year(2026).status(PayrollStatus.FINALIZED).build();
        when(payrollRepository.findById(5L)).thenReturn(Optional.of(finalized));

        assertThatThrownBy(() -> serviceWith(DEFAULT_RATES).deletePayroll(5L))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("DRAFT");
        verify(payrollRepository, never()).delete(any());
        verify(auditService, never()).record(any(), any(), any(), any());
    }

    // ── Sensitive reads ──────────────────────────────────────────────────────

    private Payroll storedPayroll() {
        Payroll payroll = Payroll.builder()
                .id(5L).employee(employee).month(10).year(2026)
                .status(PayrollStatus.DRAFT).generatedBy(hr).build();
        when(payrollRepository.findById(5L)).thenReturn(Optional.of(payroll));
        return payroll;
    }

    @Test
    void anHrManagerViewingSomeoneElsesPayslipIsAudited() {
        storedPayroll();

        serviceWith(DEFAULT_RATES).getPayrollById(5L, "hr");

        verify(auditService).recordRead(AuditAction.PAYROLL_VIEWED, "PAYROLL", "5", "employeeId=7");
    }

    @Test
    void anHrManagerViewingTheirOwnPayslipIsNotAudited() {
        storedPayroll();
        hr.setEmployee(employee); // the HR manager is employee 7 themselves

        serviceWith(DEFAULT_RATES).getPayrollById(5L, "hr");

        verify(auditService, never()).recordRead(any(), any(), any(), any());
    }

    @Test
    void anEmployeeViewingTheirOwnPayslipIsNotAudited() {
        storedPayroll().setStatus(PayrollStatus.FINALIZED);
        employeeUser();

        serviceWith(DEFAULT_RATES).getPayrollById(5L, "emp");

        verify(auditService, never()).recordRead(any(), any(), any(), any());
    }

    private void employeeUser() {
        User owner = User.builder().id(3L).username("emp").role(Role.EMPLOYEE).employee(employee).build();
        when(userRepository.findByUsername("emp")).thenReturn(Optional.of(owner));
    }

    @Test
    void anEmployeeCannotOpenTheirOwnDraftPayslip() {
        storedPayroll();
        employeeUser();

        assertThatThrownBy(() -> serviceWith(DEFAULT_RATES).getPayrollById(5L, "emp"))
                .isInstanceOf(PayslipNotReleasedException.class);
    }

    @Test
    void myPayslipsAsksOnlyForReleasedOnes() {
        employeeUser();
        var page = org.springframework.data.domain.PageRequest.of(0, 10);
        when(payrollRepository.findByEmployee_IdAndStatusInOrderByYearDescMonthDesc(
                7L, Set.of(PayrollStatus.FINALIZED, PayrollStatus.PAID), page))
                .thenReturn(org.springframework.data.domain.Page.empty());

        serviceWith(DEFAULT_RATES).getMyPayrolls("emp", page);

        verify(payrollRepository, never()).findByEmployee_IdOrderByYearDescMonthDesc(anyLong(), any());
    }

    @Test
    void listingEveryonesPayrollIsAudited() {
        when(payrollRepository.findAllWithFilters(any(), any(), any(), any()))
                .thenReturn(org.springframework.data.domain.Page.empty());

        serviceWith(DEFAULT_RATES).getAllPayrolls(10, 2026, null,
                org.springframework.data.domain.PageRequest.of(0, 10));

        verify(auditService).recordRead(eq(AuditAction.PAYROLL_LIST_VIEWED), eq("PAYROLL"), any(),
                eq("all payroll month=10 year=2026 status=null"));
    }

    @Test
    void anHrManagerListingAnotherEmployeesPayrollIsAuditedButNotTheirOwn() {
        when(employeeRepository.existsById(anyLong())).thenReturn(true);
        when(payrollRepository.findByEmployee_IdOrderByYearDescMonthDesc(anyLong(), any()))
                .thenReturn(org.springframework.data.domain.Page.empty());
        PayrollServiceImpl service = serviceWith(DEFAULT_RATES);

        service.getPayrollsByEmployee(7L, "hr", org.springframework.data.domain.PageRequest.of(0, 10));
        verify(auditService).recordRead(eq(AuditAction.PAYROLL_LIST_VIEWED), eq("EMPLOYEE"), eq("7"), any());

        org.mockito.Mockito.clearInvocations(auditService);
        hr.setEmployee(employee);
        service.getPayrollsByEmployee(7L, "hr", org.springframework.data.domain.PageRequest.of(0, 10));
        verify(auditService, never()).recordRead(any(), any(), any(), any());
    }

    private String monthLabel() {
        // Mirrors PayrollServiceImpl.monthYearLabel (MM/yyyy) for October 2026.
        return "10/2026";
    }

    // ── Notifications ────────────────────────────────────────────────────────

    private PayrollStatusUpdateRequest statusRequest(PayrollStatus status) {
        return PayrollStatusUpdateRequest.builder().status(status).build();
    }

    @Test
    void finalisingAPayslipTellsTheEmployee() {
        storedPayroll();
        User owner = User.builder().id(3L).username("emp").role(Role.EMPLOYEE).employee(employee).build();
        when(userRepository.findByEmployee_Id(7L)).thenReturn(Optional.of(owner));
        when(payrollRepository.save(any(Payroll.class))).thenAnswer(inv -> inv.getArgument(0));

        serviceWith(DEFAULT_RATES).updateStatus(5L, statusRequest(PayrollStatus.FINALIZED), "hr");

        verify(notifications).notify(eq(List.of(3L)), eq(NotificationType.PAYSLIP_READY),
                any(), org.mockito.ArgumentMatchers.contains("October 2026"), eq("/my-payslips"));
    }

    @Test
    void markingAPayslipPaidDoesNotNotifyAgain() {
        storedPayroll().setStatus(PayrollStatus.FINALIZED);
        when(payrollRepository.save(any(Payroll.class))).thenAnswer(inv -> inv.getArgument(0));

        serviceWith(DEFAULT_RATES).updateStatus(5L, statusRequest(PayrollStatus.PAID), "hr");

        verify(notifications, never()).notify(any(), any(), any(), any(), any());
    }

    @Test
    void generatingADraftDoesNotNotifyBecauseTheEmployeeCannotSeeIt() {
        serviceWith(DEFAULT_RATES).generatePayroll(
                PayrollRequest.builder().employeeId(7L).month(10).year(2026).build(), "hr");

        verify(notifications, never()).notify(any(), any(), any(), any(), any());
    }

    @Test
    void anEmployeeWithoutAnAccountIsNotNotifiedAboutAFinalisedPayslip() {
        storedPayroll();
        when(userRepository.findByEmployee_Id(7L)).thenReturn(Optional.empty());
        when(payrollRepository.save(any(Payroll.class))).thenAnswer(inv -> inv.getArgument(0));

        serviceWith(DEFAULT_RATES).updateStatus(5L, statusRequest(PayrollStatus.FINALIZED), "hr");

        verify(notifications, never()).notify(any(), any(), any(), any(), any());
    }
}
