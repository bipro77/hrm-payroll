package com.hrm.payroll.service.impl;

import com.hrm.payroll.config.PayrollRates;
import com.hrm.payroll.dto.*;
import com.hrm.payroll.entity.Employee;
import com.hrm.payroll.enums.NotificationType;
import com.hrm.payroll.service.NotificationService;
import com.hrm.payroll.entity.Leave;
import com.hrm.payroll.entity.Payroll;
import com.hrm.payroll.entity.Role;
import com.hrm.payroll.entity.User;
import com.hrm.payroll.enums.AttendanceStatus;
import com.hrm.payroll.enums.AuditAction;
import com.hrm.payroll.enums.PayrollStatus;
import com.hrm.payroll.exception.BadRequestException;
import com.hrm.payroll.exception.DuplicateResourceException;
import com.hrm.payroll.exception.PayslipNotReleasedException;
import com.hrm.payroll.exception.ResourceNotFoundException;
import com.hrm.payroll.repository.AttendanceRepository;
import com.hrm.payroll.repository.EmployeeRepository;
import com.hrm.payroll.repository.LeaveRepository;
import com.hrm.payroll.repository.PayrollRepository;
import com.hrm.payroll.repository.UserRepository;
import com.hrm.payroll.service.AuditService;
import com.hrm.payroll.service.LeaveDayCalculator;
import com.hrm.payroll.service.PayrollService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

@Slf4j
@Service
@RequiredArgsConstructor
@Transactional
public class PayrollServiceImpl implements PayrollService {

    private final PayrollRepository    payrollRepository;
    private final EmployeeRepository   employeeRepository;
    private final UserRepository       userRepository;
    private final AttendanceRepository attendanceRepository;
    private final LeaveRepository      leaveRepository;
    private final AuditService         auditService;

    // Salary component rates come from configuration (payroll.rates.*), see PayrollRates.
    private final PayrollRates         rates;

    // The working calendar (leave.*): the salary divisor and the unpaid-leave deduction must count
    // days the same way, otherwise a weekend inside an unpaid leave would be over-deducted.
    private final LeaveDayCalculator   dayCalculator;
    private final NotificationService  notifications;

    // ── Scale for intermediate BigDecimal operations ──────────────────────────
    private static final int SCALE = 2;

    /** Statuses an employee may see. A DRAFT is for HR to review. */
    private static final Set<PayrollStatus> RELEASED =
            Set.of(PayrollStatus.FINALIZED, PayrollStatus.PAID);

    // =========================================================================
    // GENERATE — SINGLE
    // =========================================================================

    @Override
    public PayrollResponse generatePayroll(PayrollRequest request, String generatorUsername) {

        // Reject if a payroll already exists for this employee+period
        if (payrollRepository.existsByEmployee_IdAndMonthAndYear(
                request.getEmployeeId(), request.getMonth(), request.getYear())) {

            throw new DuplicateResourceException(
                    "Payroll for employee ID " + request.getEmployeeId()
                    + " for " + monthYearLabel(request.getMonth(), request.getYear())
                    + " already exists");
        }

        Employee employee = findEmployee(request.getEmployeeId());
        User     generator = findUser(generatorUsername);

        Payroll payroll = buildPayroll(employee, request.getMonth(), request.getYear(),
                request.getRemarks(), generator);

        Payroll saved = payrollRepository.save(payroll);
        auditService.record(AuditAction.PAYROLL_GENERATED, "PAYROLL", String.valueOf(saved.getId()),
                "employeeId=" + employee.getId()
                        + " period=" + monthYearLabel(request.getMonth(), request.getYear()));

        return toFullResponse(saved);
    }

    // =========================================================================
    // GENERATE — BULK
    // =========================================================================

    @Override
    public List<PayrollResponse> generateBulkPayroll(BulkPayrollRequest request, String generatorUsername) {

        User generator = findUser(generatorUsername);
        List<Employee> allEmployees = employeeRepository.findAll();
        List<PayrollResponse> generated = new ArrayList<>();

        for (Employee employee : allEmployees) {

            // Skip employees with no salary configured
            if (employee.getSalary() == null || employee.getSalary().compareTo(BigDecimal.ZERO) <= 0) {
                log.warn("Skipping payroll for employee '{}' (ID {}) — no salary configured",
                        employee.getName(), employee.getId());
                continue;
            }

            // Skip if payroll already exists for this period
            if (payrollRepository.existsByEmployee_IdAndMonthAndYear(
                    employee.getId(), request.getMonth(), request.getYear())) {
                log.info("Skipping employee '{}' (ID {}) — payroll for {} already exists",
                        employee.getName(), employee.getId(),
                        monthYearLabel(request.getMonth(), request.getYear()));
                continue;
            }

            Payroll payroll = buildPayroll(employee, request.getMonth(), request.getYear(),
                    request.getRemarks(), generator);

            generated.add(toFullResponse(payrollRepository.save(payroll)));
        }

        log.info("Bulk payroll generation complete for {} — {} records created, {} skipped",
                monthYearLabel(request.getMonth(), request.getYear()),
                generated.size(),
                allEmployees.size() - generated.size());

        auditService.record(AuditAction.PAYROLL_BULK_GENERATED, "PAYROLL", null,
                "period=" + monthYearLabel(request.getMonth(), request.getYear())
                        + " created=" + generated.size()
                        + " skipped=" + (allEmployees.size() - generated.size()));

        return generated;
    }

    // =========================================================================
    // READ — MY PAYROLLS (employee self-service)
    // =========================================================================

    @Override
    @Transactional(readOnly = true)
    public Page<PayrollSummaryResponse> getMyPayrolls(String username, Pageable pageable) {

        User user = findUser(username);
        Employee employee = requireEmployee(user);

        // "My payslips" shows released payslips only, whatever the caller's role.
        return payrollRepository
                .findByEmployee_IdAndStatusInOrderByYearDescMonthDesc(employee.getId(), RELEASED, pageable)
                .map(this::toSummaryResponse);
    }

    // =========================================================================
    // READ — BY EMPLOYEE (HR+ or self)
    // =========================================================================

    @Override
    @Transactional(readOnly = true)
    public Page<PayrollSummaryResponse> getPayrollsByEmployee(
            Long employeeId, String username, Pageable pageable) {

        User user = findUser(username);

        // Employees can only access their own records
        if (!user.getRole().isAtLeast(Role.HR_MANAGER)) {
            Employee self = requireEmployee(user);
            if (!self.getId().equals(employeeId)) {
                throw new AccessDeniedException("You can only view your own payroll records");
            }
        }

        // Verify the requested employee exists
        if (!employeeRepository.existsById(employeeId)) {
            throw new ResourceNotFoundException("Employee", "id", employeeId);
        }

        if (isPrivilegedViewOfAnother(user, employeeId)) {
            auditService.recordRead(AuditAction.PAYROLL_LIST_VIEWED, "EMPLOYEE",
                    String.valueOf(employeeId), "payroll history of employee " + employeeId);
        }

        Page<Payroll> payrolls = user.getRole().isAtLeast(Role.HR_MANAGER)
                ? payrollRepository.findByEmployee_IdOrderByYearDescMonthDesc(employeeId, pageable)
                : payrollRepository.findByEmployee_IdAndStatusInOrderByYearDescMonthDesc(
                        employeeId, RELEASED, pageable);

        return payrolls.map(this::toSummaryResponse);
    }

    // =========================================================================
    // READ — ALL (HR+, with filters)
    // =========================================================================

    @Override
    @Transactional(readOnly = true)
    public Page<PayrollSummaryResponse> getAllPayrolls(
            Integer month, Integer year, String statusStr, Pageable pageable) {

        PayrollStatus status = null;
        if (statusStr != null && !statusStr.isBlank()) {
            try {
                status = PayrollStatus.valueOf(statusStr.toUpperCase());
            } catch (IllegalArgumentException e) {
                throw new BadRequestException(
                        "Invalid payroll status '" + statusStr
                        + "'. Allowed values: DRAFT, FINALIZED, PAID");
            }
        }

        Page<PayrollSummaryResponse> result = payrollRepository
                .findAllWithFilters(month, year, status, pageable)
                .map(this::toSummaryResponse);

        // This endpoint is HR-only, so every call is a privileged read of everyone's pay.
        auditService.recordRead(AuditAction.PAYROLL_LIST_VIEWED, "PAYROLL", null,
                "all payroll month=" + month + " year=" + year + " status=" + status);

        return result;
    }

    // =========================================================================
    // READ — SINGLE (HR+ or own record)
    // =========================================================================

    @Override
    @Transactional(readOnly = true)
    public PayrollResponse getPayrollById(Long payrollId, String username) {

        Payroll payroll = findPayroll(payrollId);
        User    user    = findUser(username);

        // Employees can only view their own payslips
        if (!user.getRole().isAtLeast(Role.HR_MANAGER)) {
            Employee self = requireEmployee(user);
            if (!payroll.getEmployee().getId().equals(self.getId())) {
                throw new AccessDeniedException("You can only view your own payslips");
            }
            // A draft has not been checked yet; its figures can still change.
            if (!RELEASED.contains(payroll.getStatus())) {
                throw new PayslipNotReleasedException("This payslip has not been finalised yet");
            }
        }

        if (isPrivilegedViewOfAnother(user, payroll.getEmployee().getId())) {
            auditService.recordRead(AuditAction.PAYROLL_VIEWED, "PAYROLL", String.valueOf(payrollId),
                    "employeeId=" + payroll.getEmployee().getId());
        }

        return toFullResponse(payroll);
    }

    /**
     * True when an HR manager or above reads data that belongs to someone else. Reading your
     * own record is not audited (it would be noise), and ordinary employees cannot read
     * other people's records at all.
     */
    private boolean isPrivilegedViewOfAnother(User viewer, Long employeeId) {
        if (!viewer.getRole().isAtLeast(Role.HR_MANAGER)) {
            return false;
        }
        Employee own = viewer.getEmployee();
        return own == null || !own.getId().equals(employeeId);
    }

    // =========================================================================
    // UPDATE STATUS
    // =========================================================================

    @Override
    public PayrollResponse updateStatus(
            Long payrollId, PayrollStatusUpdateRequest request, String username) {

        Payroll payroll = findPayroll(payrollId);
        PayrollStatus current  = payroll.getStatus();
        PayrollStatus requested = request.getStatus();

        // Validate the requested transition
        validateStatusTransition(current, requested);

        payroll.setStatus(requested);

        // Append or replace the remarks if provided
        if (request.getRemarks() != null && !request.getRemarks().isBlank()) {
            payroll.setRemarks(request.getRemarks());
        }

        Payroll saved = payrollRepository.save(payroll);
        auditService.record(AuditAction.PAYROLL_STATUS_CHANGED, "PAYROLL", String.valueOf(saved.getId()),
                current + " -> " + requested);

        // A draft is hidden from the employee, so they hear about the payslip only once it is released.
        if (requested == PayrollStatus.FINALIZED) {
            notifyPayslipReady(saved);
        }

        return toFullResponse(saved);
    }

    // =========================================================================
    // DELETE
    // =========================================================================

    @Override
    public void deletePayroll(Long payrollId) {

        Payroll payroll = findPayroll(payrollId);

        if (payroll.getStatus() != PayrollStatus.DRAFT) {
            throw new BadRequestException(
                    "Only DRAFT payroll records can be deleted. "
                    + "Current status: " + payroll.getStatus());
        }

        auditService.record(AuditAction.PAYROLL_DELETED, "PAYROLL", String.valueOf(payroll.getId()),
                "employeeId=" + payroll.getEmployee().getId()
                        + " period=" + monthYearLabel(payroll.getMonth(), payroll.getYear()));
        payrollRepository.delete(payroll);
    }

    // =========================================================================
    // CORE PAYROLL CALCULATION
    // =========================================================================

    /**
     * Builds a complete Payroll entity for one employee for one month.
     *
     * Calculation order:
     *   1. Derive working days (Mon–Fri count for the month).
     *   2. Count present days from the Attendance table.
     *   3. Count unpaid leave days from the Leave table.
     *   4. Compute earnings (HRA, transport, medical, gross).
     *   5. Compute deductions (PF, professional tax, income tax, unpaid leave).
     *   6. Derive net salary.
     */
    private Payroll buildPayroll(
            Employee employee, int month, int year, String remarks, User generator) {

        if (employee.getSalary() == null || employee.getSalary().compareTo(BigDecimal.ZERO) <= 0) {
            throw new BadRequestException(
                    "Employee '" + employee.getName() + "' has no valid salary configured");
        }

        BigDecimal basic       = employee.getSalary().setScale(SCALE, RoundingMode.HALF_UP);
        int        workingDays = countBusinessDays(month, year);

        // ── Attendance: present days ─────────────────────────────────────────
        BigDecimal presentDays = calculatePresentDays(employee.getId(), month, year);

        // ── Leave: unpaid leave days within the month ────────────────────────
        YearMonth  payMonth        = YearMonth.of(year, month);
        List<Leave> unpaidLeaves   = leaveRepository.findApprovedUnpaidLeavesOverlappingMonth(
                employee.getId(), payMonth.atDay(1), payMonth.atEndOfMonth());
        BigDecimal unpaidLeaveDays = calculateUnpaidLeaveDays(unpaidLeaves, payMonth);

        // ── Attendance: days marked absent ───────────────────────────────────
        BigDecimal absentDays = calculateAbsentDays(employee.getId(), payMonth, unpaidLeaves);

        // ── Earnings ─────────────────────────────────────────────────────────
        BigDecimal hra               = percent(basic, rates.houseRentAllowance());
        BigDecimal transport         = percent(basic, rates.transportAllowance());
        BigDecimal medical           = percent(basic, rates.medicalAllowance());
        BigDecimal gross             = basic.add(hra).add(transport).add(medical);

        // ── Deductions ────────────────────────────────────────────────────────
        BigDecimal pf                = percent(basic, rates.providentFund());
        BigDecimal professionalTax   = rates.professionalTaxFlat().setScale(SCALE, RoundingMode.HALF_UP);
        BigDecimal incomeTax         = percent(gross, rates.incomeTax());

        // Per-day salary for unpaid leave deduction
        BigDecimal perDaySalary      = workingDays > 0
                ? basic.divide(BigDecimal.valueOf(workingDays), SCALE, RoundingMode.HALF_UP)
                : BigDecimal.ZERO.setScale(SCALE);

        BigDecimal unpaidDeduction   = perDaySalary
                .multiply(unpaidLeaveDays)
                .setScale(SCALE, RoundingMode.HALF_UP);

        // The rounded per-day share times many days can overshoot the basic salary by a few paise
        // (50,000 / 22 = 2,272.73, times 22 = 50,000.06). Attendance-based cuts never exceed what
        // is left of the basic salary after unpaid leave.
        BigDecimal absentDeduction   = perDaySalary
                .multiply(absentDays)
                .setScale(SCALE, RoundingMode.HALF_UP)
                .min(basic.subtract(unpaidDeduction).max(BigDecimal.ZERO));

        BigDecimal totalDeductions   = pf.add(professionalTax).add(incomeTax)
                .add(unpaidDeduction).add(absentDeduction);
        BigDecimal net               = gross.subtract(totalDeductions)
                                            .max(BigDecimal.ZERO.setScale(SCALE));

        return Payroll.builder()
                .employee(employee)
                .month(month)
                .year(year)
                .workingDays(workingDays)
                .presentDays(presentDays)
                .unpaidLeaveDays(unpaidLeaveDays)
                .absentDays(absentDays)
                .basicSalary(basic)
                .hra(hra)
                .transportAllowance(transport)
                .medicalAllowance(medical)
                .grossSalary(gross)
                .pfDeduction(pf)
                .professionalTax(professionalTax)
                .incomeTax(incomeTax)
                .unpaidLeaveDeduction(unpaidDeduction)
                .absentDeduction(absentDeduction)
                .totalDeductions(totalDeductions)
                .netSalary(net)
                .status(PayrollStatus.DRAFT)
                .generatedBy(generator)
                .remarks(remarks)
                .build();
    }

    // =========================================================================
    // CALCULATION HELPERS
    // =========================================================================

    /**
     * Counts the working days in the given month (weekends and holidays excluded, per leave.*).
     * These are the billable working days used as the per-day salary divisor.
     */
    private int countBusinessDays(int month, int year) {
        YearMonth ym = YearMonth.of(year, month);
        return (int) dayCalculator.workingDays(ym.atDay(1), ym.atEndOfMonth());
    }

    /**
     * Sums the present days for an employee in a month from the Attendance table.
     *
     * - PRESENT    → counts as 1.0 day
     * - HALF_DAY   → counts as 0.5 day
     * - All others → 0 (ABSENT, ON_LEAVE, HOLIDAY do not count as attendance)
     *
     * Why not ON_LEAVE? Leave-based attendance is captured separately via the
     * Leave entity; counting it here would double-count those days.
     */
    private BigDecimal calculatePresentDays(Long employeeId, int month, int year) {

        List<Object[]> statusCounts =
                attendanceRepository.countByStatusForMonth(employeeId, year, month);

        BigDecimal total = BigDecimal.ZERO;
        for (Object[] row : statusCounts) {
            AttendanceStatus status = (AttendanceStatus) row[0];
            long count              = (long) row[1];

            if (status == AttendanceStatus.PRESENT) {
                total = total.add(BigDecimal.valueOf(count));
            } else if (status == AttendanceStatus.HALF_DAY) {
                total = total.add(BigDecimal.valueOf(count).multiply(new BigDecimal("0.5")));
            }
        }

        return total.setScale(1, RoundingMode.HALF_UP);
    }

    /**
     * Calculates total unpaid leave days that overlap with the pay month.
     *
     * Handles leaves that span month boundaries by clamping each leave's
     * date range to [firstDay, lastDay] before counting.
     */
    private BigDecimal calculateUnpaidLeaveDays(List<Leave> unpaidLeaves, YearMonth ym) {

        LocalDate firstDay = ym.atDay(1);
        LocalDate lastDay  = ym.atEndOfMonth();

        // Only working days are deducted: the per-day salary is basic / working days, so a weekend
        // or holiday inside the leave must not cost a day's pay. Clamped to the month so leaves
        // that cross a month boundary are split correctly.
        long totalDays = 0;
        for (Leave leave : unpaidLeaves) {
            totalDays += dayCalculator.workingDaysWithin(
                    leave.getStartDate(), leave.getEndDate(), firstDay, lastDay);
        }

        return BigDecimal.valueOf(totalDays).setScale(1, RoundingMode.HALF_UP);
    }

    /**
     * Counts the working days in the month that attendance marks ABSENT.
     *
     * - Only recorded ABSENT days count. A day with no attendance record is not treated as
     *   absent, so a missing entry never costs the employee a day's pay by accident.
     * - Weekends and holidays are skipped, because the per-day salary only spreads over working days.
     * - A day already covered by approved unpaid leave is skipped, so it is deducted once, not twice.
     */
    private BigDecimal calculateAbsentDays(Long employeeId, YearMonth ym, List<Leave> unpaidLeaves) {
        long days = attendanceRepository
                .findAbsentDates(employeeId, ym.atDay(1), ym.atEndOfMonth())
                .stream()
                .filter(dayCalculator::isWorkingDay)
                .filter(date -> unpaidLeaves.stream().noneMatch(
                        leave -> !date.isBefore(leave.getStartDate()) && !date.isAfter(leave.getEndDate())))
                .count();

        return BigDecimal.valueOf(days).setScale(1, RoundingMode.HALF_UP);
    }

    /**
     * Applies a percentage rate to a base amount and rounds to 2 decimal places.
     *
     * Using HALF_UP to match standard accounting rounding conventions.
     */
    private BigDecimal percent(BigDecimal base, BigDecimal rate) {
        return base.multiply(rate).setScale(SCALE, RoundingMode.HALF_UP);
    }

    // =========================================================================
    // STATUS TRANSITION VALIDATION
    // =========================================================================

    /**
     * Enforces the one-way status chain: DRAFT → FINALIZED → PAID.
     *
     * - Moving to the same status is rejected (idempotent updates are a client bug).
     * - Backwards transitions are rejected to protect payroll integrity.
     */
    private void validateStatusTransition(PayrollStatus current, PayrollStatus requested) {

        if (current == requested) {
            throw new BadRequestException(
                    "Payroll is already in " + current + " status");
        }

        boolean valid = (current == PayrollStatus.DRAFT     && requested == PayrollStatus.FINALIZED)
                     || (current == PayrollStatus.FINALIZED && requested == PayrollStatus.PAID);

        if (!valid) {
            throw new BadRequestException(
                    "Invalid status transition: " + current + " → " + requested
                    + ". Allowed chain: DRAFT → FINALIZED → PAID");
        }
    }

    // =========================================================================
    // RESPONSE MAPPERS
    // =========================================================================

    private PayrollResponse toFullResponse(Payroll p) {
        PayrollResponse.PayrollResponseBuilder builder = PayrollResponse.builder()
                .id(p.getId())
                .employeeId(p.getEmployee().getId())
                .employeeName(p.getEmployee().getName())
                .employeeDepartment(p.getEmployee().getDepartment())
                .employeeDesignation(p.getEmployee().getDesignation())
                .employeeEmail(p.getEmployee().getEmail())
                .month(p.getMonth())
                .year(p.getYear())
                .workingDays(p.getWorkingDays())
                .presentDays(p.getPresentDays())
                .unpaidLeaveDays(p.getUnpaidLeaveDays())
                .absentDays(p.getAbsentDays())
                .basicSalary(p.getBasicSalary())
                .hra(p.getHra())
                .transportAllowance(p.getTransportAllowance())
                .medicalAllowance(p.getMedicalAllowance())
                .grossSalary(p.getGrossSalary())
                .pfDeduction(p.getPfDeduction())
                .professionalTax(p.getProfessionalTax())
                .incomeTax(p.getIncomeTax())
                .unpaidLeaveDeduction(p.getUnpaidLeaveDeduction())
                .absentDeduction(p.getAbsentDeduction())
                .totalDeductions(p.getTotalDeductions())
                .netSalary(p.getNetSalary())
                .status(p.getStatus())
                .generatedAt(p.getGeneratedAt())
                .remarks(p.getRemarks());

        if (p.getGeneratedBy() != null) {
            builder.generatedById(p.getGeneratedBy().getId())
                   .generatedByUsername(p.getGeneratedBy().getUsername());
        }

        return builder.build();
    }

    private PayrollSummaryResponse toSummaryResponse(Payroll p) {
        return PayrollSummaryResponse.builder()
                .id(p.getId())
                .employeeId(p.getEmployee().getId())
                .employeeName(p.getEmployee().getName())
                .employeeDepartment(p.getEmployee().getDepartment())
                .month(p.getMonth())
                .year(p.getYear())
                .grossSalary(p.getGrossSalary())
                .totalDeductions(p.getTotalDeductions())
                .netSalary(p.getNetSalary())
                .status(p.getStatus())
                .generatedAt(p.getGeneratedAt())
                .build();
    }

    // =========================================================================
    // PRIVATE LOOKUP HELPERS
    // =========================================================================

    private User findUser(String username) {
        return userRepository.findByUsername(username)
                .orElseThrow(() -> new ResourceNotFoundException("User", "username", username));
    }

    private Employee findEmployee(Long employeeId) {
        return employeeRepository.findById(employeeId)
                .orElseThrow(() -> new ResourceNotFoundException("Employee", "id", employeeId));
    }

    private Payroll findPayroll(Long payrollId) {
        return payrollRepository.findById(payrollId)
                .orElseThrow(() -> new ResourceNotFoundException("Payroll", "id", payrollId));
    }

    private Employee requireEmployee(User user) {
        if (user.getEmployee() == null) {
            throw new BadRequestException("Your account is not linked to an employee profile");
        }
        return user.getEmployee();
    }

    private void notifyPayslipReady(Payroll payroll) {
        String period = java.time.Month.of(payroll.getMonth())
                .getDisplayName(java.time.format.TextStyle.FULL, java.util.Locale.ENGLISH) + " " + payroll.getYear();
        userRepository.findByEmployee_Id(payroll.getEmployee().getId()).ifPresent(user ->
                notifications.notify(List.of(user.getId()), NotificationType.PAYSLIP_READY,
                        "Payslip ready", "Your payslip for " + period + " is ready to view.", "/my-payslips"));
    }

    private String monthYearLabel(int month, int year) {
        return String.format("%02d/%d", month, year);
    }
}
