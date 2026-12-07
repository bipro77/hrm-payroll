package com.hrm.payroll;

import com.hrm.payroll.dto.AutoMarkResult;
import com.hrm.payroll.dto.PayrollRequest;
import com.hrm.payroll.dto.PayrollResponse;
import com.hrm.payroll.entity.Attendance;
import com.hrm.payroll.entity.Employee;
import com.hrm.payroll.entity.Leave;
import com.hrm.payroll.enums.AttendanceStatus;
import com.hrm.payroll.enums.LeaveStatus;
import com.hrm.payroll.enums.LeaveType;
import com.hrm.payroll.repository.AttendanceRepository;
import com.hrm.payroll.repository.EmployeeRepository;
import com.hrm.payroll.repository.LeaveRepository;
import com.hrm.payroll.service.AttendanceAutoMarkService;
import com.hrm.payroll.service.PayrollService;
import com.hrm.payroll.support.FullStackTestBase;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import java.math.BigDecimal;
import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The nightly marking against real PostgreSQL: the NOT EXISTS and leave queries, the unique
 * (employee, date) index, and the effect on payroll.
 */
@SpringBootTest(
        webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {FullStackTestBase.NO_ENV_FILE, "attendance.auto-absent.enabled=false"})
class AttendanceAutoMarkIntegrationTest extends FullStackTestBase {

    // Tue 10 Nov 2026 is a working day, long enough ago to be a finished day.
    private static final LocalDate DAY = LocalDate.of(2026, 11, 10);

    @Autowired private AttendanceAutoMarkService autoMarkService;
    @Autowired private AttendanceRepository attendanceRepository;
    @Autowired private EmployeeRepository employeeRepository;
    @Autowired private LeaveRepository leaveRepository;
    @Autowired private PayrollService payrollService;

    private Employee employee(String name, LocalDate joined) {
        return employeeRepository.save(Employee.builder()
                .name(name).email(name.toLowerCase() + "@example.test")
                .department("QA").designation("Tester").salary(new BigDecimal("22000"))
                .joiningDate(joined).build());
    }

    private Attendance status(Employee e, AttendanceStatus status) {
        return attendanceRepository.findByEmployee_IdAndAttendanceDate(e.getId(), DAY)
                .orElseThrow(() -> new AssertionError("no record for " + e.getName()));
    }

    @Test
    void missingDaysBecomeAbsentOrOnLeaveAndPayrollDeductsTheAbsence() {
        Employee absentOne = employee("Absentee", LocalDate.of(2026, 1, 1));
        Employee present = employee("Presentee", LocalDate.of(2026, 1, 1));
        Employee onLeave = employee("Leaver", LocalDate.of(2026, 1, 1));
        Employee notJoined = employee("Newcomer", DAY.plusDays(5));

        attendanceRepository.save(Attendance.builder().employee(present)
                .attendanceDate(DAY).status(AttendanceStatus.PRESENT).build());
        leaveRepository.save(Leave.builder().employee(onLeave).leaveType(LeaveType.ANNUAL)
                .startDate(DAY).endDate(DAY).reason("Rest").status(LeaveStatus.APPROVED).build());

        AutoMarkResult first = autoMarkService.markMissingAttendance(DAY);

        assertThat(status(absentOne, AttendanceStatus.ABSENT).getStatus()).isEqualTo(AttendanceStatus.ABSENT);
        assertThat(status(present, AttendanceStatus.PRESENT).getStatus()).isEqualTo(AttendanceStatus.PRESENT);
        assertThat(status(onLeave, AttendanceStatus.ON_LEAVE).getStatus()).isEqualTo(AttendanceStatus.ON_LEAVE);
        assertThat(attendanceRepository.findByEmployee_IdAndAttendanceDate(notJoined.getId(), DAY)).isEmpty();
        assertThat(first.markedAbsent()).isGreaterThanOrEqualTo(1);

        // Running it again changes nothing.
        AutoMarkResult second = autoMarkService.markMissingAttendance(DAY);
        assertThat(second.markedAbsent()).isZero();
        assertThat(second.markedOnLeave()).isZero();

        // The absence now reaches payroll: one absent day of 21 working days in November 2026.
        PayrollRequest request = new PayrollRequest();
        request.setEmployeeId(absentOne.getId());
        request.setMonth(11);
        request.setYear(2026);
        PayrollResponse payroll = payrollService.generatePayroll(request, "test.admin");
        assertThat(payroll.getAbsentDays()).isEqualByComparingTo("1");
        assertThat(payroll.getAbsentDeduction()).isEqualByComparingTo("1047.62"); // 22000 / 21
    }
}
