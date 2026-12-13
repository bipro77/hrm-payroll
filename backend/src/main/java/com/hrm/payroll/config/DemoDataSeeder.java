package com.hrm.payroll.config;

import com.hrm.payroll.dto.PayrollRequest;
import com.hrm.payroll.entity.Attendance;
import com.hrm.payroll.entity.Employee;
import com.hrm.payroll.entity.Leave;
import com.hrm.payroll.entity.Role;
import com.hrm.payroll.entity.User;
import com.hrm.payroll.enums.AttendanceStatus;
import com.hrm.payroll.enums.LeaveStatus;
import com.hrm.payroll.enums.LeaveType;
import com.hrm.payroll.repository.AttendanceRepository;
import com.hrm.payroll.repository.EmployeeRepository;
import com.hrm.payroll.repository.LeaveRepository;
import com.hrm.payroll.repository.UserRepository;
import com.hrm.payroll.service.LeaveDayCalculator;
import com.hrm.payroll.service.PayrollService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.CommandLineRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;

/**
 * Fills an empty demo installation with invented people and records. Active only with the
 * "demo" profile. Does nothing once the demo HR account exists, and writes everything in one
 * transaction so a failure never leaves half a demo behind.
 */
@Slf4j
@Component
@Profile("demo")
public class DemoDataSeeder implements CommandLineRunner {

    public static final String HR_USERNAME = "demo.hr";
    public static final String EMPLOYEE_USERNAME = "demo.employee";
    private static final int MIN_PASSWORD_LENGTH = 8;

    private final EmployeeRepository employeeRepository;
    private final UserRepository userRepository;
    private final AttendanceRepository attendanceRepository;
    private final LeaveRepository leaveRepository;
    private final PayrollService payrollService;
    private final LeaveDayCalculator dayCalculator;
    private final PasswordEncoder passwordEncoder;
    private final TransactionTemplate transaction;
    private final String password;

    public DemoDataSeeder(EmployeeRepository employeeRepository, UserRepository userRepository,
                          AttendanceRepository attendanceRepository, LeaveRepository leaveRepository,
                          PayrollService payrollService, LeaveDayCalculator dayCalculator,
                          PasswordEncoder passwordEncoder, TransactionTemplate transaction,
                          @Value("${demo.password:}") String password) {
        this.employeeRepository = employeeRepository;
        this.userRepository = userRepository;
        this.attendanceRepository = attendanceRepository;
        this.leaveRepository = leaveRepository;
        this.payrollService = payrollService;
        this.dayCalculator = dayCalculator;
        this.passwordEncoder = passwordEncoder;
        this.transaction = transaction;
        this.password = password;
    }

    @Override
    public void run(String... args) {
        if (password.length() < MIN_PASSWORD_LENGTH) {
            throw new IllegalStateException(
                    "The demo profile needs DEMO_PASSWORD with at least " + MIN_PASSWORD_LENGTH + " characters");
        }
        if (userRepository.existsByUsername(HR_USERNAME)) {
            return;
        }
        transaction.executeWithoutResult(status -> seed());
        log.info("Demo data seeded");
    }

    private void seed() {
        LocalDate today = LocalDate.now();
        YearMonth lastMonth = YearMonth.from(today).minusMonths(1);
        LocalDate joined = lastMonth.minusMonths(1).atDay(1);

        List<Employee> staff = new ArrayList<>();
        staff.add(employee("Nadia Karim", "nadia", "HR", "HR Manager", 60000, joined));
        staff.add(employee("Arif Hossain", "arif", "IT", "Software Engineer", 55000, joined));
        staff.add(employee("Sumaiya Rahman", "sumaiya", "Finance", "Accountant", 45000, joined));
        staff.add(employee("Imran Chowdhury", "imran", "IT", "QA Engineer", 40000, joined));
        staff.add(employee("Farzana Akter", "farzana", "Admin", "Office Executive", 32000, joined));

        User hr = account(HR_USERNAME, Role.HR_MANAGER, staff.get(0));
        account(EMPLOYEE_USERNAME, Role.EMPLOYEE, staff.get(1));

        LocalDate leaveDay = workingDayOnOrAfter(lastMonth.atDay(10));
        leave(staff.get(1), LeaveType.CASUAL, leaveDay, LeaveStatus.APPROVED, hr, "Family event");
        leave(staff.get(1), LeaveType.ANNUAL, workingDayOnOrAfter(today.plusDays(14)),
                LeaveStatus.PENDING, null, "Short holiday");
        leave(staff.get(3), LeaveType.SICK, workingDayOnOrAfter(today.plusDays(3)),
                LeaveStatus.PENDING, null, "Medical appointment");
        leave(staff.get(4), LeaveType.CASUAL, workingDayOnOrAfter(lastMonth.atDay(20)),
                LeaveStatus.REJECTED, hr, "Personal work");

        // Attendance from the start of last month up to yesterday, with one absence to show.
        LocalDate absentDay = workingDayOnOrAfter(lastMonth.atDay(15));
        for (LocalDate day : lastMonth.atDay(1).datesUntil(today).filter(dayCalculator::isWorkingDay).toList()) {
            for (Employee person : staff) {
                if (day.equals(leaveDay) && person.equals(staff.get(1))) {
                    attendance(person, day, AttendanceStatus.ON_LEAVE);
                } else if (day.equals(absentDay) && person.equals(staff.get(3))) {
                    attendance(person, day, AttendanceStatus.ABSENT);
                } else {
                    attendance(person, day, AttendanceStatus.PRESENT);
                }
            }
        }

        for (Employee person : staff) {
            payrollService.generatePayroll(PayrollRequest.builder()
                    .employeeId(person.getId())
                    .month(lastMonth.getMonthValue())
                    .year(lastMonth.getYear())
                    .build(), HR_USERNAME);
        }
    }

    private Employee employee(String name, String mailbox, String department, String designation,
                              int salary, LocalDate joined) {
        return employeeRepository.save(Employee.builder()
                .name(name)
                .email(mailbox + "@demo.example.test")
                .department(department)
                .designation(designation)
                .salary(BigDecimal.valueOf(salary))
                .joiningDate(joined)
                .build());
    }

    private User account(String username, Role role, Employee employee) {
        return userRepository.save(User.builder()
                .username(username)
                .email(username + "@demo.example.test")
                .password(passwordEncoder.encode(password))
                .role(role)
                .active(true)
                .employee(employee)
                .build());
    }

    private void leave(Employee employee, LeaveType type, LocalDate day, LeaveStatus status,
                       User reviewer, String reason) {
        leaveRepository.save(Leave.builder()
                .employee(employee)
                .leaveType(type)
                .startDate(day)
                .endDate(day)
                .reason(reason)
                .status(status)
                .reviewedBy(reviewer)
                .reviewedAt(reviewer == null ? null : day.minusDays(2).atTime(11, 0))
                .build());
    }

    private void attendance(Employee employee, LocalDate day, AttendanceStatus status) {
        boolean present = status == AttendanceStatus.PRESENT;
        attendanceRepository.save(Attendance.builder()
                .employee(employee)
                .attendanceDate(day)
                .status(status)
                .checkInTime(present ? LocalTime.of(9, 0) : null)
                .checkOutTime(present ? LocalTime.of(17, 30) : null)
                .hoursWorked(present ? 8.5 : null)
                .build());
    }

    private LocalDate workingDayOnOrAfter(LocalDate date) {
        LocalDate day = date;
        while (!dayCalculator.isWorkingDay(day)) {
            day = day.plusDays(1);
        }
        return day;
    }
}
