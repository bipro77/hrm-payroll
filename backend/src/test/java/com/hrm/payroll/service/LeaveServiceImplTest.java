package com.hrm.payroll.service;

import com.hrm.payroll.dto.LeaveRequest;
import com.hrm.payroll.dto.LeaveResponse;
import com.hrm.payroll.dto.LeaveReviewRequest;
import com.hrm.payroll.entity.Employee;
import com.hrm.payroll.entity.Leave;
import com.hrm.payroll.entity.Role;
import com.hrm.payroll.entity.User;
import com.hrm.payroll.enums.LeaveStatus;
import com.hrm.payroll.enums.LeaveType;
import com.hrm.payroll.exception.BadRequestException;
import com.hrm.payroll.repository.LeaveRepository;
import com.hrm.payroll.repository.UserRepository;
import com.hrm.payroll.service.impl.LeaveServiceImpl;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.access.AccessDeniedException;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class LeaveServiceImplTest {

    @Mock private LeaveRepository leaveRepository;
    @Mock private UserRepository userRepository;

    private LeaveServiceImpl service;

    private Employee employee;
    private User employeeUser;

    @BeforeEach
    void setUp() {
        service = new LeaveServiceImpl(leaveRepository, userRepository);
        employee = Employee.builder().id(10L).name("Emp One").email("e1@x.com").build();
        employeeUser = User.builder().id(1L).username("emp").email("e1@x.com")
                .role(Role.EMPLOYEE).employee(employee).build();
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
}
