package com.hrm.payroll.service;

import com.hrm.payroll.config.LeaveRules;
import com.hrm.payroll.dto.AutoMarkResult;
import com.hrm.payroll.entity.Attendance;
import com.hrm.payroll.entity.Employee;
import com.hrm.payroll.enums.AttendanceStatus;
import com.hrm.payroll.enums.AuditAction;
import com.hrm.payroll.exception.BadRequestException;
import com.hrm.payroll.repository.AttendanceRepository;
import com.hrm.payroll.repository.EmployeeRepository;
import com.hrm.payroll.repository.LeaveRepository;
import com.hrm.payroll.service.impl.AttendanceAutoMarkServiceImpl;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class AttendanceAutoMarkServiceImplTest {

    // Tue 10 Nov 2026 is a working day; Sat 14 Nov 2026 is a weekend.
    private static final LocalDate TUESDAY = LocalDate.of(2026, 11, 10);
    private static final LocalDate SATURDAY = LocalDate.of(2026, 11, 14);

    private final AttendanceRepository attendanceRepository = mock(AttendanceRepository.class);
    private final EmployeeRepository employeeRepository = mock(EmployeeRepository.class);
    private final LeaveRepository leaveRepository = mock(LeaveRepository.class);
    private final AuditService auditService = mock(AuditService.class);

    private AttendanceAutoMarkServiceImpl service;

    @BeforeEach
    void setUp() {
        LeaveRules rules = new LeaveRules(
                Set.of(DayOfWeek.SATURDAY, DayOfWeek.SUNDAY), Set.of(LocalDate.of(2026, 11, 11)));
        service = new AttendanceAutoMarkServiceImpl(attendanceRepository, employeeRepository,
                leaveRepository, new LeaveDayCalculator(rules), auditService);
    }

    private static Employee employee(long id, LocalDate joined) {
        return Employee.builder().id(id).name("E" + id).email("e" + id + "@x.com")
                .joiningDate(joined).createdAt(LocalDateTime.of(2026, 1, 1, 9, 0)).build();
    }

    @SuppressWarnings("unchecked")
    private List<Attendance> saved() {
        ArgumentCaptor<List<Attendance>> captor = ArgumentCaptor.forClass(List.class);
        verify(attendanceRepository).saveAll(captor.capture());
        return captor.getValue();
    }

    @Test
    void anEmployeeWithNoRecordIsMarkedAbsent() {
        when(employeeRepository.findWithoutAttendanceOn(TUESDAY))
                .thenReturn(List.of(employee(1, LocalDate.of(2026, 1, 1))));

        AutoMarkResult result = service.markMissingAttendance(TUESDAY);

        assertThat(result.markedAbsent()).isEqualTo(1);
        assertThat(result.markedOnLeave()).isZero();
        Attendance row = saved().get(0);
        assertThat(row.getStatus()).isEqualTo(AttendanceStatus.ABSENT);
        assertThat(row.getAttendanceDate()).isEqualTo(TUESDAY);
        assertThat(row.getNotes()).contains("Auto-marked");
        verify(auditService).record(eq(AuditAction.ATTENDANCE_AUTO_MARKED), eq("ATTENDANCE"),
                eq("2026-11-10"), contains("absent=1"));
    }

    @Test
    void anEmployeeOnApprovedLeaveIsMarkedOnLeaveNotAbsent() {
        when(employeeRepository.findWithoutAttendanceOn(TUESDAY))
                .thenReturn(List.of(employee(1, LocalDate.of(2026, 1, 1)), employee(2, LocalDate.of(2026, 1, 1))));
        when(leaveRepository.findEmployeeIdsOnApprovedLeave(TUESDAY)).thenReturn(List.of(2L));

        AutoMarkResult result = service.markMissingAttendance(TUESDAY);

        assertThat(result.markedAbsent()).isEqualTo(1);
        assertThat(result.markedOnLeave()).isEqualTo(1);
        assertThat(saved()).extracting(a -> a.getEmployee().getId(), Attendance::getStatus)
                .containsExactlyInAnyOrder(
                        org.assertj.core.groups.Tuple.tuple(1L, AttendanceStatus.ABSENT),
                        org.assertj.core.groups.Tuple.tuple(2L, AttendanceStatus.ON_LEAVE));
    }

    @Test
    void anEmployeeWhoHadNotJoinedYetIsSkipped() {
        when(employeeRepository.findWithoutAttendanceOn(TUESDAY))
                .thenReturn(List.of(employee(1, TUESDAY.plusDays(1))));

        AutoMarkResult result = service.markMissingAttendance(TUESDAY);

        assertThat(result.markedAbsent()).isZero();
        verify(attendanceRepository, never()).saveAll(any());
    }

    @Test
    void theJoiningDayItselfCounts() {
        when(employeeRepository.findWithoutAttendanceOn(TUESDAY))
                .thenReturn(List.of(employee(1, TUESDAY)));

        assertThat(service.markMissingAttendance(TUESDAY).markedAbsent()).isEqualTo(1);
    }

    @Test
    void withoutAJoiningDateTheCreationDayIsUsed() {
        Employee legacy = Employee.builder().id(1L).name("L").email("l@x.com")
                .createdAt(TUESDAY.plusDays(2).atStartOfDay()).build();
        when(employeeRepository.findWithoutAttendanceOn(TUESDAY)).thenReturn(List.of(legacy));

        assertThat(service.markMissingAttendance(TUESDAY).markedAbsent()).isZero();
    }

    @Test
    void aWeekendIsNotMarkedAtAll() {
        AutoMarkResult result = service.markMissingAttendance(SATURDAY);

        assertThat(result.markedAbsent()).isZero();
        verify(employeeRepository, never()).findWithoutAttendanceOn(any());
        verify(attendanceRepository, never()).saveAll(any());
    }

    @Test
    void aHolidayIsNotMarkedAtAll() {
        AutoMarkResult result = service.markMissingAttendance(LocalDate.of(2026, 11, 11));

        assertThat(result.markedAbsent()).isZero();
        verify(attendanceRepository, never()).saveAll(any());
    }

    @Test
    void todayAndFutureDaysAreRefused() {
        assertThatThrownBy(() -> service.markMissingAttendance(LocalDate.now()))
                .isInstanceOf(BadRequestException.class);
        assertThatThrownBy(() -> service.markMissingAttendance(LocalDate.now().plusDays(3)))
                .isInstanceOf(BadRequestException.class);
    }

    @Test
    void nothingIsWrittenOrAuditedWhenEveryoneHasARecord() {
        when(employeeRepository.findWithoutAttendanceOn(TUESDAY)).thenReturn(List.of());

        AutoMarkResult result = service.markMissingAttendance(TUESDAY);

        assertThat(result.markedAbsent()).isZero();
        verify(attendanceRepository, never()).saveAll(any());
        verify(auditService, never()).record(any(), any(), any(), any());
    }
}
