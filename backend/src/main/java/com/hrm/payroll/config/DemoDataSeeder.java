package com.hrm.payroll.config;

import com.hrm.payroll.dto.PayrollRequest;
import com.hrm.payroll.dto.PayrollStatusUpdateRequest;
import com.hrm.payroll.entity.Attendance;
import com.hrm.payroll.entity.Employee;
import com.hrm.payroll.entity.Leave;
import com.hrm.payroll.entity.Role;
import com.hrm.payroll.entity.User;
import com.hrm.payroll.enums.AttendanceStatus;
import com.hrm.payroll.enums.LeaveStatus;
import com.hrm.payroll.enums.LeaveType;
import com.hrm.payroll.enums.NotificationType;
import com.hrm.payroll.enums.PayrollStatus;
import com.hrm.payroll.repository.AttendanceRepository;
import com.hrm.payroll.repository.EmployeeRepository;
import com.hrm.payroll.repository.LeaveRepository;
import com.hrm.payroll.repository.NotificationRepository;
import com.hrm.payroll.repository.PayrollRepository;
import com.hrm.payroll.repository.UserRepository;
import com.hrm.payroll.service.LeaveDayCalculator;
import com.hrm.payroll.service.NotificationService;
import com.hrm.payroll.service.PayrollService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.CommandLineRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Fills an empty demo installation with invented people and records. Active only with the
 * "demo" profile. People and accounts are created once, in one transaction so a failure never
 * leaves half a demo behind. Attendance and payslips are then topped up at startup and every
 * night, so the dashboard does not go stale.
 */
@Slf4j
@Component
@Profile("demo")
public class DemoDataSeeder implements CommandLineRunner {

    public static final String HR_USERNAME = "demo.hr";
    public static final String EMPLOYEE_USERNAME = "demo.employee";
    private static final int MIN_PASSWORD_LENGTH = 8;
    private static final String DEMO_DOMAIN = "@demo.example.test";
    private static final List<String> DEMO_EMAILS = List.of("nadia", "arif", "sumaiya", "imran", "farzana")
            .stream().map(mailbox -> mailbox + DEMO_DOMAIN).toList();
    /** The two people the demo accounts sign in as, and the mailbox each was given. */
    private static final Map<String, String> ACCOUNT_MAILBOXES =
            Map.of(HR_USERNAME, "nadia", EMPLOYEE_USERNAME, "arif");

    private final EmployeeRepository employeeRepository;
    private final UserRepository userRepository;
    private final AttendanceRepository attendanceRepository;
    private final LeaveRepository leaveRepository;
    private final PayrollRepository payrollRepository;
    private final PayrollService payrollService;
    private final NotificationService notificationService;
    private final NotificationRepository notificationRepository;
    private final LeaveDayCalculator dayCalculator;
    private final PasswordEncoder passwordEncoder;
    private final TransactionTemplate transaction;
    private final String password;

    public DemoDataSeeder(EmployeeRepository employeeRepository, UserRepository userRepository,
                          AttendanceRepository attendanceRepository, LeaveRepository leaveRepository,
                          PayrollService payrollService, NotificationService notificationService,
                          NotificationRepository notificationRepository,
                          LeaveDayCalculator dayCalculator,
                          PayrollRepository payrollRepository,
                          PasswordEncoder passwordEncoder, TransactionTemplate transaction,
                          @Value("${demo.password:}") String password) {
        this.employeeRepository = employeeRepository;
        this.userRepository = userRepository;
        this.attendanceRepository = attendanceRepository;
        this.leaveRepository = leaveRepository;
        this.payrollRepository = payrollRepository;
        this.payrollService = payrollService;
        this.notificationService = notificationService;
        this.notificationRepository = notificationRepository;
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
        if (!userRepository.existsByUsername(HR_USERNAME)) {
            transaction.executeWithoutResult(status -> seed());
            log.info("Demo data seeded");
        }
        refresh();
    }

    /**
     * Fills in attendance up to today and the payslips for last month and this month. Touches only
     * the invented demo employees and skips whatever already exists. Staff are found by their
     * demo email, so the two people behind the demo accounts first get theirs back if someone
     * edited it; otherwise they would silently drop out of the nightly top-up.
     */
    @Scheduled(cron = "0 5 0 * * *")
    public void refresh() {
        transaction.executeWithoutResult(status -> {
            restoreAccountEmails();
            LocalDate today = LocalDate.now();
            YearMonth thisMonth = YearMonth.from(today);
            List<Employee> staff = DEMO_EMAILS.stream()
                    .flatMap(email -> employeeRepository.findByEmail(email).stream())
                    .toList();
            // A demo that was set up before the org chart and notifications existed gets them too.
            arrangeOrgChart(staff);
            addSampleNotifications();

            for (Employee person : staff) {
                thisMonth.minusMonths(1).atDay(1).datesUntil(today.plusDays(1))
                        .filter(dayCalculator::isWorkingDay)
                        .forEach(day -> topUpAttendance(person, day, today));

                for (YearMonth month : List.of(thisMonth.minusMonths(1), thisMonth)) {
                    if (!payrollRepository.existsByEmployee_IdAndMonthAndYear(
                            person.getId(), month.getMonthValue(), month.getYear())) {
                        generatePayslip(person, month);
                    }
                }
                // Last month is over, so its payslip is paid; this month's stays a draft.
                pay(person, thisMonth.minusMonths(1));
            }
        });
    }

    /**
     * Puts back the invented email of the employee behind each demo account. An address that
     * somebody else already uses is left alone, since emails are unique.
     */
    private void restoreAccountEmails() {
        ACCOUNT_MAILBOXES.forEach((username, mailbox) ->
                userRepository.findByUsername(username).map(User::getEmployee).ifPresent(person -> {
                    String expected = mailbox + DEMO_DOMAIN;
                    if (!expected.equals(person.getEmail()) && !employeeRepository.existsByEmail(expected)) {
                        log.info("Restoring the demo email of {}", person.getName());
                        person.setEmail(expected);
                        employeeRepository.save(person);
                    }
                }));
    }

    /** Today's record has no check-out yet; it is completed once the day is over. */
    private void topUpAttendance(Employee person, LocalDate day, LocalDate today) {
        attendanceRepository.findByEmployee_IdAndAttendanceDate(person.getId(), day).ifPresentOrElse(
                existing -> {
                    if (day.isBefore(today) && existing.getStatus() == AttendanceStatus.PRESENT
                            && existing.getCheckOutTime() == null) {
                        existing.setCheckOutTime(LocalTime.of(17, 30));
                        existing.setHoursWorked(8.5);
                        attendanceRepository.save(existing);
                    }
                },
                () -> attendance(person, day, AttendanceStatus.PRESENT, day.isBefore(today)));
    }

    private void generatePayslip(Employee person, YearMonth month) {
        payrollService.generatePayroll(PayrollRequest.builder()
                .employeeId(person.getId())
                .month(month.getMonthValue())
                .year(month.getYear())
                .build(), HR_USERNAME);
    }

    private void pay(Employee person, YearMonth month) {
        payrollRepository.findByEmployee_IdAndMonthAndYear(person.getId(), month.getMonthValue(), month.getYear())
                .ifPresent(payslip -> {
                    PayrollStatus status = payslip.getStatus();
                    if (status == PayrollStatus.DRAFT) {
                        changeStatus(payslip.getId(), PayrollStatus.FINALIZED);
                    }
                    if (status != PayrollStatus.PAID) {
                        changeStatus(payslip.getId(), PayrollStatus.PAID);
                    }
                });
    }

    private void changeStatus(Long payslipId, PayrollStatus status) {
        payrollService.updateStatus(payslipId,
                PayrollStatusUpdateRequest.builder().status(status).build(), HR_USERNAME);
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

        arrangeOrgChart(staff);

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
            generatePayslip(person, lastMonth);
        }
    }

    /**
     * HR at the top, most of the team under them, QA under the engineer. Only done while nobody
     * has a manager yet, so it never overwrites an arrangement someone chose. The staff list is in
     * the order of {@link #DEMO_EMAILS}.
     */
    private void arrangeOrgChart(List<Employee> staff) {
        if (staff.size() != DEMO_EMAILS.size() || staff.stream().anyMatch(e -> e.getManager() != null)) {
            return;
        }
        for (int i : new int[] {1, 2, 4}) {
            staff.get(i).setManager(staff.get(0));
        }
        staff.get(3).setManager(staff.get(1));
        employeeRepository.saveAll(staff);
    }

    /** A few notifications so the bell is not empty on a first visit. Only when there are none at all. */
    private void addSampleNotifications() {
        if (notificationRepository.count() > 0) {
            return;
        }
        User hr = userRepository.findByUsername(HR_USERNAME).orElse(null);
        User arif = userRepository.findByUsername(EMPLOYEE_USERNAME).orElse(null);
        if (hr == null || arif == null) {
            return;
        }
        notificationService.notify(List.of(hr.getId()), NotificationType.LEAVE_REQUESTED,
                "New leave request", "Arif Hossain asked for annual leave.", "/leaves");
        notificationService.notify(List.of(hr.getId()), NotificationType.LEAVE_REQUESTED,
                "New leave request", "Imran Chowdhury asked for sick leave.", "/leaves");
        notificationService.notify(List.of(arif.getId()), NotificationType.LEAVE_APPROVED,
                "Leave approved", "Your casual leave was approved.", "/my-leaves");
    }

    private Employee employee(String name, String mailbox, String department, String designation,
                              int salary, LocalDate joined) {
        return employeeRepository.save(Employee.builder()
                .name(name)
                .email(mailbox + DEMO_DOMAIN)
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
        attendance(employee, day, status, true);
    }

    private void attendance(Employee employee, LocalDate day, AttendanceStatus status, boolean dayOver) {
        boolean present = status == AttendanceStatus.PRESENT;
        attendanceRepository.save(Attendance.builder()
                .employee(employee)
                .attendanceDate(day)
                .status(status)
                .checkInTime(present ? LocalTime.of(9, 0) : null)
                .checkOutTime(present && dayOver ? LocalTime.of(17, 30) : null)
                .hoursWorked(present && dayOver ? 8.5 : null)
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
