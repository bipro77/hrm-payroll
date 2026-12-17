package com.hrm.payroll.service;

import com.hrm.payroll.config.LeaveRules;
import com.hrm.payroll.dto.LeaveRequest;
import com.hrm.payroll.dto.LeaveResponse;
import com.hrm.payroll.dto.LeaveReviewRequest;
import com.hrm.payroll.entity.Employee;
import com.hrm.payroll.entity.Leave;
import com.hrm.payroll.entity.Role;
import com.hrm.payroll.entity.User;
import com.hrm.payroll.enums.AuditAction;
import com.hrm.payroll.enums.LeaveStatus;
import com.hrm.payroll.enums.LeaveType;
import com.hrm.payroll.exception.BadRequestException;
import com.hrm.payroll.repository.EmployeeRepository;
import com.hrm.payroll.repository.LeaveRepository;
import com.hrm.payroll.repository.UserRepository;
import com.hrm.payroll.service.impl.LeaveServiceImpl;
import org.junit.jupiter.api.BeforeEach;
import com.hrm.payroll.enums.NotificationType;
import com.hrm.payroll.service.NotificationService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.access.AccessDeniedException;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class LeaveServiceImplTest {

    @Mock private LeaveRepository leaveRepository;
    @Mock private UserRepository userRepository;
    @Mock private EmployeeRepository employeeRepository;
    @Mock private AuditService auditService;
    @Mock private NotificationService notifications;

    private LeaveServiceImpl service;

    private Employee employee;
    private User employeeUser;

    @BeforeEach
    void setUp() {
        // The balance tests below reason in plain calendar days, so they use a seven-day week.
        // The working-calendar tests further down build their own service with real weekends.
        service = serviceWith(new LeaveRules(Set.of(), Set.of()));
        employee = Employee.builder().id(10L).name("Emp One").email("e1@x.com").build();
        employeeUser = User.builder().id(1L).username("emp").email("e1@x.com")
                .role(Role.EMPLOYEE).employee(employee).build();
        lenient().when(employeeRepository.findByIdForUpdate(10L)).thenReturn(Optional.of(employee));
    }

    private LeaveServiceImpl serviceWith(LeaveRules rules) {
        return new LeaveServiceImpl(leaveRepository, userRepository, employeeRepository,
                auditService, new LeaveDayCalculator(rules), notifications);
    }

    // ---------- yearly balance ----------

    private LeaveRequest request(LeaveType type, String start, String end) {
        return LeaveRequest.builder()
                .leaveType(type)
                .startDate(LocalDate.parse(start))
                .endDate(LocalDate.parse(end))
                .reason("Test")
                .build();
    }

    private Leave existing(LeaveType type, String start, String end) {
        return Leave.builder().employee(employee).leaveType(type)
                .startDate(LocalDate.parse(start)).endDate(LocalDate.parse(end))
                .status(LeaveStatus.APPROVED).build();
    }

    private void stubApply(List<Leave> alreadyTaken) {
        when(userRepository.findByUsername("emp")).thenReturn(Optional.of(employeeUser));
        when(leaveRepository.findActiveLeavesOfTypeOverlapping(eq(10L), any(), any(), any()))
                .thenReturn(alreadyTaken);
        // Lenient: the rejection tests deliberately never reach save().
        lenient().when(leaveRepository.save(any(Leave.class))).thenAnswer(inv -> inv.getArgument(0));
    }

    @Test
    void theBalanceUsesTheSameCountingAsApplying() {
        when(userRepository.findByUsername("emp")).thenReturn(Optional.of(employeeUser));
        when(leaveRepository.findActiveLeavesOfTypeOverlapping(eq(10L), any(), any(), any()))
                .thenReturn(List.of());
        // Starts in the year before: only the two days inside 2027 count.
        when(leaveRepository.findActiveLeavesOfTypeOverlapping(eq(10L), eq(LeaveType.ANNUAL), any(), any()))
                .thenReturn(List.of(existing(LeaveType.ANNUAL, "2026-12-30", "2027-01-02")));

        var balance = service.getMyBalance("emp", 2027);

        assertThat(balance).extracting(b -> b.leaveType()).doesNotContain(LeaveType.UNPAID);
        assertThat(balance).filteredOn(b -> b.leaveType() == LeaveType.ANNUAL)
                .singleElement()
                .satisfies(b -> {
                    assertThat(b.used()).isEqualTo(2);
                    assertThat(b.remaining()).isEqualTo(16);
                });
    }

    @Test
    void leaveWithinAllowanceIsAccepted() {
        stubApply(List.of());

        LeaveResponse response = service.applyLeave("emp", request(LeaveType.ANNUAL, "2027-01-10", "2027-01-12"));

        assertThat(response.getStatus()).isEqualTo(LeaveStatus.PENDING);
        verify(leaveRepository).save(any(Leave.class));
    }

    @Test
    void leaveReachingExactlyTheAllowanceIsAccepted() {
        // 15 days taken + 3 requested = 18 = ANNUAL allowance
        stubApply(List.of(existing(LeaveType.ANNUAL, "2027-02-01", "2027-02-15")));

        service.applyLeave("emp", request(LeaveType.ANNUAL, "2027-03-01", "2027-03-03"));

        verify(leaveRepository).save(any(Leave.class));
    }

    @Test
    void leaveOverTheAllowanceIsRejected() {
        // 16 days taken + 3 requested = 19 > 18
        stubApply(List.of(existing(LeaveType.ANNUAL, "2027-02-01", "2027-02-16")));

        assertThatThrownBy(() ->
                service.applyLeave("emp", request(LeaveType.ANNUAL, "2027-03-01", "2027-03-03")))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("Insufficient Annual Leave balance for 2027");
        verify(leaveRepository, never()).save(any());
    }

    @Test
    void singleRequestLongerThanAllowanceIsRejected() {
        stubApply(List.of());

        // 19 days in one request
        assertThatThrownBy(() ->
                service.applyLeave("emp", request(LeaveType.ANNUAL, "2027-04-01", "2027-04-19")))
                .isInstanceOf(BadRequestException.class);
        verify(leaveRepository, never()).save(any());
    }

    @Test
    void requestSpanningTwoYearsIsCheckedAgainstEachYear() {
        // 2027 already has 17 days; the request puts 2 days in 2027 -> 19 > 18
        stubApply(List.of(existing(LeaveType.ANNUAL, "2027-01-05", "2027-01-21")));

        assertThatThrownBy(() ->
                service.applyLeave("emp", request(LeaveType.ANNUAL, "2026-12-30", "2027-01-02")))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("2027");
    }

    @Test
    void unpaidLeaveIsNotCapped() {
        when(userRepository.findByUsername("emp")).thenReturn(Optional.of(employeeUser));
        when(leaveRepository.save(any(Leave.class))).thenAnswer(inv -> inv.getArgument(0));

        service.applyLeave("emp", request(LeaveType.UNPAID, "2027-01-01", "2027-06-30"));

        verify(leaveRepository, never())
                .findActiveLeavesOfTypeOverlapping(any(), any(), any(), any());
        verify(leaveRepository).save(any(Leave.class));
    }

    // ---------- working calendar (weekends and holidays) ----------

    private static final LeaveRules SAT_SUN = new LeaveRules(
            Set.of(java.time.DayOfWeek.SATURDAY, java.time.DayOfWeek.SUNDAY), Set.of());

    /** 17 working days (Mon 2027-02-01 to Tue 2027-02-23) of the 18 allowed. */
    private Leave seventeenWorkingDaysTaken() {
        return existing(LeaveType.ANNUAL, "2027-02-01", "2027-02-23");
    }

    @Test
    void weekendDaysInsideARequestDoNotUseBalance() {
        stubApply(List.of(seventeenWorkingDaysTaken()));

        // Sat 2027-03-06 to Mon 2027-03-08: three calendar days but one working day -> 18 of 18.
        serviceWith(SAT_SUN).applyLeave("emp", request(LeaveType.ANNUAL, "2027-03-06", "2027-03-08"));

        verify(leaveRepository).save(any(Leave.class));
    }

    @Test
    void workingDaysStillCountTowardsTheLimitAcrossAWeekend() {
        stubApply(List.of(seventeenWorkingDaysTaken()));

        // Fri 2027-03-05 to Mon 2027-03-08: two working days -> 19 of 18.
        assertThatThrownBy(() ->
                serviceWith(SAT_SUN).applyLeave("emp", request(LeaveType.ANNUAL, "2027-03-05", "2027-03-08")))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("17 of 18 days already taken or pending, 2 requested");
        verify(leaveRepository, never()).save(any());
    }

    @Test
    void holidayInsideARequestDoesNotUseBalance() {
        stubApply(List.of(seventeenWorkingDaysTaken()));
        LeaveRules withHoliday = new LeaveRules(
                Set.of(java.time.DayOfWeek.SATURDAY, java.time.DayOfWeek.SUNDAY),
                Set.of(LocalDate.parse("2027-03-03")));

        // Tue 2027-03-02 and Wed 2027-03-03 (a holiday): one working day -> 18 of 18.
        serviceWith(withHoliday).applyLeave("emp", request(LeaveType.ANNUAL, "2027-03-02", "2027-03-03"));

        verify(leaveRepository).save(any(Leave.class));
    }

    @Test
    void requestMadeOnlyOfWeekendDaysIsRejected() {
        when(userRepository.findByUsername("emp")).thenReturn(Optional.of(employeeUser));

        // Sat 2027-03-06 and Sun 2027-03-07.
        assertThatThrownBy(() ->
                serviceWith(SAT_SUN).applyLeave("emp", request(LeaveType.UNPAID, "2027-03-06", "2027-03-07")))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("no working days");
        verify(leaveRepository, never()).save(any());
    }

    // ---------- concurrency ----------

    @Test
    void employeeRowIsLockedBeforeTheChecksAndTheInsert() {
        stubApply(List.of());

        service.applyLeave("emp", request(LeaveType.ANNUAL, "2027-01-10", "2027-01-12"));

        InOrder order = inOrder(employeeRepository, leaveRepository);
        order.verify(employeeRepository).findByIdForUpdate(10L);
        order.verify(leaveRepository).existsOverlappingLeave(eq(10L), any(), any());
        order.verify(leaveRepository).save(any(Leave.class));
    }

    // ---------- cancelling ----------

    private Leave leaveOf(Employee owner, LeaveStatus status, LocalDate start) {
        return Leave.builder().id(5L).employee(owner).leaveType(LeaveType.ANNUAL)
                .startDate(start).endDate(start.plusDays(1)).status(status).build();
    }

    private void stubCancel(Leave leave, User caller) {
        when(leaveRepository.findById(5L)).thenReturn(Optional.of(leave));
        when(userRepository.findByUsername(caller.getUsername())).thenReturn(Optional.of(caller));
        lenient().when(leaveRepository.save(any(Leave.class))).thenAnswer(inv -> inv.getArgument(0));
    }

    @Test
    void employeeCanCancelOwnPendingLeave() {
        Leave leave = leaveOf(employee, LeaveStatus.PENDING, LocalDate.now().plusDays(10));
        stubCancel(leave, employeeUser);

        assertThat(service.cancelLeave(5L, "emp").getStatus()).isEqualTo(LeaveStatus.CANCELLED);
        verify(auditService).record(eq(AuditAction.LEAVE_CANCELLED), eq("Leave"), eq("5"), any());
    }

    @Test
    void employeeCanCancelOwnApprovedLeaveThatHasNotStarted() {
        Leave leave = leaveOf(employee, LeaveStatus.APPROVED, LocalDate.now().plusDays(10));
        stubCancel(leave, employeeUser);

        assertThat(service.cancelLeave(5L, "emp").getStatus()).isEqualTo(LeaveStatus.CANCELLED);
        verify(auditService).record(eq(AuditAction.LEAVE_CANCELLED), eq("Leave"), eq("5"), any());
    }

    @Test
    void employeeCannotCancelOwnApprovedLeaveThatStartsToday() {
        Leave leave = leaveOf(employee, LeaveStatus.APPROVED, LocalDate.now());
        stubCancel(leave, employeeUser);

        assertThatThrownBy(() -> service.cancelLeave(5L, "emp"))
                .isInstanceOf(BadRequestException.class);
        assertThat(leave.getStatus()).isEqualTo(LeaveStatus.APPROVED);
        verify(leaveRepository, never()).save(any());
        verify(auditService, never()).record(any(), any(), any(), any());
    }

    @Test
    void employeeCannotCancelOwnRejectedLeave() {
        Leave leave = leaveOf(employee, LeaveStatus.REJECTED, LocalDate.now().plusDays(10));
        stubCancel(leave, employeeUser);

        assertThatThrownBy(() -> service.cancelLeave(5L, "emp"))
                .isInstanceOf(BadRequestException.class);
        verify(leaveRepository, never()).save(any());
    }

    @Test
    void employeeCannotCancelAnotherEmployeesLeave() {
        Employee other = Employee.builder().id(11L).name("Emp Two").email("e2@x.com").build();
        Leave leave = leaveOf(other, LeaveStatus.PENDING, LocalDate.now().plusDays(10));
        stubCancel(leave, employeeUser);

        assertThatThrownBy(() -> service.cancelLeave(5L, "emp"))
                .isInstanceOf(AccessDeniedException.class);
        assertThat(leave.getStatus()).isEqualTo(LeaveStatus.PENDING);
        verify(leaveRepository, never()).save(any());
    }

    @Test
    void hrCanCancelAnotherEmployeesApprovedLeaveEvenOnceStarted() {
        Employee hrEmployee = Employee.builder().id(99L).name("HR Person").email("hr@x.com").build();
        Leave leave = leaveOf(employee, LeaveStatus.APPROVED, LocalDate.now().minusDays(1));
        stubCancel(leave, User.builder().id(2L).username("hr").email("hr@x.com")
                .role(Role.HR_MANAGER).employee(hrEmployee).build());

        assertThat(service.cancelLeave(5L, "hr").getStatus()).isEqualTo(LeaveStatus.CANCELLED);
        verify(auditService).record(eq(AuditAction.LEAVE_CANCELLED), eq("Leave"), eq("5"), any());
    }

    @Test
    void hrCannotCancelAnotherEmployeesRejectedLeave() {
        Leave leave = leaveOf(employee, LeaveStatus.REJECTED, LocalDate.now().plusDays(10));
        stubCancel(leave, User.builder().id(2L).username("hr").email("hr@x.com")
                .role(Role.HR_MANAGER).build());

        assertThatThrownBy(() -> service.cancelLeave(5L, "hr"))
                .isInstanceOf(BadRequestException.class);
        verify(leaveRepository, never()).save(any());
    }

    @Test
    void hrFollowsTheEmployeeRulesForTheirOwnLeave() {
        Employee hrEmployee = Employee.builder().id(99L).name("HR Person").email("hr@x.com").build();
        Leave leave = leaveOf(hrEmployee, LeaveStatus.APPROVED, LocalDate.now());
        stubCancel(leave, User.builder().id(2L).username("hr").email("hr@x.com")
                .role(Role.HR_MANAGER).employee(hrEmployee).build());

        // Their own leave that has started cannot be cancelled by them: the HR power is for others.
        assertThatThrownBy(() -> service.cancelLeave(5L, "hr"))
                .isInstanceOf(BadRequestException.class);
        verify(leaveRepository, never()).save(any());
    }

    // ---------- self review ----------

    private Leave pendingLeaveOf(Employee owner) {
        return Leave.builder().id(5L).employee(owner).leaveType(LeaveType.SICK)
                .startDate(LocalDate.parse("2027-01-10")).endDate(LocalDate.parse("2027-01-11"))
                .status(LeaveStatus.PENDING).build();
    }

    private User hrLinkedTo(Employee linked) {
        return User.builder().id(2L).username("hr").email("hr@x.com")
                .role(Role.HR_MANAGER).employee(linked).build();
    }

    @Test
    void reviewerCannotApproveOwnLeave() {
        Leave leave = pendingLeaveOf(employee);
        when(leaveRepository.findById(5L)).thenReturn(Optional.of(leave));
        when(userRepository.findByUsername("hr")).thenReturn(Optional.of(hrLinkedTo(employee)));

        assertThatThrownBy(() -> service.approveLeave(5L, "hr", new LeaveReviewRequest()))
                .isInstanceOf(AccessDeniedException.class);
        assertThat(leave.getStatus()).isEqualTo(LeaveStatus.PENDING);
        verify(leaveRepository, never()).save(any());
    }

    @Test
    void reviewerCannotRejectOwnLeave() {
        Leave leave = pendingLeaveOf(employee);
        when(leaveRepository.findById(5L)).thenReturn(Optional.of(leave));
        when(userRepository.findByUsername("hr")).thenReturn(Optional.of(hrLinkedTo(employee)));

        assertThatThrownBy(() -> service.rejectLeave(5L, "hr", new LeaveReviewRequest()))
                .isInstanceOf(AccessDeniedException.class);
        verify(leaveRepository, never()).save(any());
    }

    @Test
    void reviewerCanApproveAnotherEmployeesLeave() {
        Employee hrEmployee = Employee.builder().id(99L).name("HR Person").email("hr@x.com").build();
        Leave leave = pendingLeaveOf(employee);
        when(leaveRepository.findById(5L)).thenReturn(Optional.of(leave));
        when(userRepository.findByUsername("hr")).thenReturn(Optional.of(hrLinkedTo(hrEmployee)));
        when(leaveRepository.save(any(Leave.class))).thenAnswer(inv -> inv.getArgument(0));

        LeaveResponse response = service.approveLeave(5L, "hr", new LeaveReviewRequest());

        assertThat(response.getStatus()).isEqualTo(LeaveStatus.APPROVED);
    }

    @Test
    void reviewerWithoutEmployeeProfileCanApprove() {
        User admin = User.builder().id(3L).username("admin").email("a@x.com").role(Role.ADMIN).build();
        Leave leave = pendingLeaveOf(employee);
        when(leaveRepository.findById(5L)).thenReturn(Optional.of(leave));
        when(userRepository.findByUsername("admin")).thenReturn(Optional.of(admin));
        when(leaveRepository.save(any(Leave.class))).thenAnswer(inv -> inv.getArgument(0));

        LeaveResponse response = service.approveLeave(5L, "admin", new LeaveReviewRequest());

        assertThat(response.getStatus()).isEqualTo(LeaveStatus.APPROVED);
    }

    // ---------- notifications ----------

    @Test
    void applyingTellsEveryReviewerExceptTheApplicant() {
        stubApply(List.of());
        User hr = User.builder().id(2L).username("hr").role(Role.HR_MANAGER).active(true).build();
        User admin = User.builder().id(3L).username("admin").role(Role.ADMIN).active(true).build();
        when(userRepository.findByRoleInAndActiveTrue(any())).thenReturn(List.of(hr, admin, employeeUser));

        service.applyLeave("emp", request(LeaveType.ANNUAL, "2027-01-10", "2027-01-12"));

        verify(notifications).notify(eq(List.of(2L, 3L)), eq(NotificationType.LEAVE_REQUESTED),
                any(), org.mockito.ArgumentMatchers.contains("Emp One"), eq("/leaves"));
    }

    @Test
    void approvingTellsTheApplicant() {
        Leave leave = pendingLeaveOf(employee);
        when(leaveRepository.findById(5L)).thenReturn(Optional.of(leave));
        when(userRepository.findByUsername("hr")).thenReturn(Optional.of(hrLinkedTo(null)));
        when(userRepository.findByEmployee_Id(10L)).thenReturn(Optional.of(employeeUser));
        when(leaveRepository.save(any(Leave.class))).thenAnswer(inv -> inv.getArgument(0));

        service.approveLeave(5L, "hr", new LeaveReviewRequest());

        verify(notifications).notify(eq(List.of(1L)), eq(NotificationType.LEAVE_APPROVED),
                any(), org.mockito.ArgumentMatchers.contains("was approved"), eq("/my-leaves"));
    }

    @Test
    void rejectingTellsTheApplicant() {
        Leave leave = pendingLeaveOf(employee);
        when(leaveRepository.findById(5L)).thenReturn(Optional.of(leave));
        when(userRepository.findByUsername("hr")).thenReturn(Optional.of(hrLinkedTo(null)));
        when(userRepository.findByEmployee_Id(10L)).thenReturn(Optional.of(employeeUser));
        when(leaveRepository.save(any(Leave.class))).thenAnswer(inv -> inv.getArgument(0));

        service.rejectLeave(5L, "hr", new LeaveReviewRequest());

        verify(notifications).notify(eq(List.of(1L)), eq(NotificationType.LEAVE_REJECTED),
                any(), org.mockito.ArgumentMatchers.contains("was not approved"), eq("/my-leaves"));
    }

    @Test
    void anEmployeeWithoutAnAccountHasNoOneToTell() {
        Leave leave = pendingLeaveOf(employee);
        when(leaveRepository.findById(5L)).thenReturn(Optional.of(leave));
        when(userRepository.findByUsername("hr")).thenReturn(Optional.of(hrLinkedTo(null)));
        when(userRepository.findByEmployee_Id(10L)).thenReturn(Optional.empty());
        when(leaveRepository.save(any(Leave.class))).thenAnswer(inv -> inv.getArgument(0));

        service.approveLeave(5L, "hr", new LeaveReviewRequest());

        verify(notifications, never()).notify(any(), any(), any(), any(), any());
    }
}
