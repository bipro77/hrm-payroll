package com.hrm.payroll.service.impl;

import com.hrm.payroll.dto.AttendanceRequest;
import com.hrm.payroll.dto.AttendanceResponse;
import com.hrm.payroll.dto.AttendanceSummaryResponse;
import com.hrm.payroll.entity.Attendance;
import com.hrm.payroll.entity.Employee;
import com.hrm.payroll.entity.User;
import com.hrm.payroll.enums.AttendanceStatus;
import com.hrm.payroll.exception.BadRequestException;
import com.hrm.payroll.exception.ResourceNotFoundException;
import com.hrm.payroll.repository.AttendanceRepository;
import com.hrm.payroll.repository.EmployeeRepository;
import com.hrm.payroll.repository.UserRepository;
import com.hrm.payroll.service.AttendanceService;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalTime;
import java.time.temporal.ChronoUnit;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Service
@RequiredArgsConstructor
@Transactional
public class AttendanceServiceImpl implements AttendanceService {

    private final AttendanceRepository attendanceRepository;
    private final UserRepository       userRepository;
    private final EmployeeRepository   employeeRepository;

    // ==============================
    // CHECK IN
    // ==============================

    @Override
    public AttendanceResponse checkIn(String username) {
        User user = findUser(username);
        Employee employee = requireEmployee(user);
        LocalDate today = LocalDate.now();

        if (attendanceRepository.existsByEmployee_IdAndAttendanceDate(employee.getId(), today)) {
            throw new BadRequestException("Attendance already recorded for today. Use check-out to complete your record.");
        }

        Attendance attendance = Attendance.builder()
                .employee(employee)
                .attendanceDate(today)
                .checkInTime(LocalTime.now())
                .status(AttendanceStatus.PRESENT)
                .recordedBy(user)
                .build();

        return toResponse(attendanceRepository.save(attendance));
    }

    // ==============================
    // CHECK OUT
    // ==============================

    @Override
    public AttendanceResponse checkOut(String username) {
        User user = findUser(username);
        Employee employee = requireEmployee(user);
        LocalDate today = LocalDate.now();

        Attendance attendance = attendanceRepository
                .findByEmployee_IdAndAttendanceDate(employee.getId(), today)
                .orElseThrow(() -> new BadRequestException("No check-in found for today. Please check in first."));

        if (attendance.getCheckOutTime() != null) {
            throw new BadRequestException("You have already checked out for today.");
        }

        LocalTime checkOut = LocalTime.now();

        if (!checkOut.isAfter(attendance.getCheckInTime())) {
            throw new BadRequestException("Check-out time must be after check-in time.");
        }

        double hours = ChronoUnit.MINUTES.between(attendance.getCheckInTime(), checkOut) / 60.0;

        // Mark as HALF_DAY if worked less than 4 hours
        AttendanceStatus resolvedStatus = hours < 4.0 ? AttendanceStatus.HALF_DAY : AttendanceStatus.PRESENT;

        attendance.setCheckOutTime(checkOut);
        attendance.setHoursWorked(Math.round(hours * 100.0) / 100.0);
        attendance.setStatus(resolvedStatus);
        attendance.setRecordedBy(user);

        return toResponse(attendanceRepository.save(attendance));
    }

    // ==============================
    // EMPLOYEE — MY ATTENDANCE
    // ==============================

    @Override
    @Transactional(readOnly = true)
    public Page<AttendanceResponse> getMyAttendance(
            String username,
            LocalDate from,
            LocalDate to,
            AttendanceStatus status,
            Pageable pageable) {

        User user = findUser(username);
        Employee employee = requireEmployee(user);

        return attendanceRepository
                .findByEmployeeIdWithFilters(employee.getId(), from, to, status, pageable)
                .map(this::toResponse);
    }

    // ==============================
    // EMPLOYEE — MY SUMMARY
    // ==============================

    @Override
    @Transactional(readOnly = true)
    public AttendanceSummaryResponse getMySummary(String username, int year, int month) {
        User user = findUser(username);
        Employee employee = requireEmployee(user);
        return buildSummary(employee, year, month);
    }

    // ==============================
    // HR+ — ALL ATTENDANCE
    // ==============================

    @Override
    @Transactional(readOnly = true)
    public Page<AttendanceResponse> getAllAttendance(LocalDate from, LocalDate to, Pageable pageable) {
        if (from != null && to != null) {
            return attendanceRepository.findAllByDateRange(from, to, pageable).map(this::toResponse);
        }
        return attendanceRepository.findAll(pageable).map(this::toResponse);
    }

    // ==============================
    // HR+ — EMPLOYEE ATTENDANCE
    // ==============================

    @Override
    @Transactional(readOnly = true)
    public Page<AttendanceResponse> getEmployeeAttendance(
            Long employeeId,
            LocalDate from,
            LocalDate to,
            AttendanceStatus status,
            Pageable pageable) {

        requireEmployeeExists(employeeId);
        return attendanceRepository
                .findByEmployeeIdWithFilters(employeeId, from, to, status, pageable)
                .map(this::toResponse);
    }

    // ==============================
    // HR+ — EMPLOYEE SUMMARY
    // ==============================

    @Override
    @Transactional(readOnly = true)
    public AttendanceSummaryResponse getEmployeeSummary(Long employeeId, int year, int month) {
        Employee employee = findEmployeeById(employeeId);
        return buildSummary(employee, year, month);
    }

    // ==============================
    // HR+ — OVERRIDE (CREATE)
    // ==============================

    @Override
    public AttendanceResponse overrideAttendance(Long employeeId, AttendanceRequest request, String adminUsername) {
        Employee employee = findEmployeeById(employeeId);
        User admin = findUser(adminUsername);

        LocalDate date = request.getAttendanceDate();
        if (date == null) {
            throw new BadRequestException("attendanceDate is required for HR override.");
        }

        if (attendanceRepository.existsByEmployee_IdAndAttendanceDate(employeeId, date)) {
            throw new BadRequestException(
                    "An attendance record already exists for employee " + employeeId + " on " + date +
                    ". Use the update endpoint to modify it.");
        }

        validateCheckTimes(request.getCheckInTime(), request.getCheckOutTime());

        Attendance attendance = Attendance.builder()
                .employee(employee)
                .attendanceDate(date)
                .checkInTime(request.getCheckInTime())
                .checkOutTime(request.getCheckOutTime())
                .hoursWorked(calculateHours(request.getCheckInTime(), request.getCheckOutTime()))
                .status(request.getStatus() != null ? request.getStatus() : AttendanceStatus.PRESENT)
                .notes(request.getNotes())
                .recordedBy(admin)
                .build();

        return toResponse(attendanceRepository.save(attendance));
    }

    // ==============================
    // HR+ — UPDATE
    // ==============================

    @Override
    public AttendanceResponse updateAttendance(Long attendanceId, AttendanceRequest request, String adminUsername) {
        Attendance attendance = findAttendance(attendanceId);
        User admin = findUser(adminUsername);

        validateCheckTimes(request.getCheckInTime(), request.getCheckOutTime());

        if (request.getCheckInTime()  != null) attendance.setCheckInTime(request.getCheckInTime());
        if (request.getCheckOutTime() != null) attendance.setCheckOutTime(request.getCheckOutTime());
        if (request.getStatus()       != null) attendance.setStatus(request.getStatus());
        if (request.getNotes()        != null) attendance.setNotes(request.getNotes());

        // Recalculate hours if both times are now set
        if (attendance.getCheckInTime() != null && attendance.getCheckOutTime() != null) {
            attendance.setHoursWorked(
                    calculateHours(attendance.getCheckInTime(), attendance.getCheckOutTime())
            );
        }

        attendance.setRecordedBy(admin);
        return toResponse(attendanceRepository.save(attendance));
    }

    // ==============================
    // HR+ — DASHBOARD STAT
    // ==============================

    @Override
    @Transactional(readOnly = true)
    public long countPresentToday() {
        return attendanceRepository.countPresentOn(LocalDate.now());
    }

    // ==============================
    // PRIVATE HELPERS
    // ==============================

    private User findUser(String username) {
        return userRepository.findByUsername(username)
                .orElseThrow(() -> new ResourceNotFoundException("User", "username", username));
    }

    private Employee requireEmployee(User user) {
        if (user.getEmployee() == null) {
            throw new BadRequestException("Your account is not linked to an employee profile.");
        }
        return user.getEmployee();
    }

    private Employee findEmployeeById(Long employeeId) {
        return employeeRepository.findById(employeeId)
                .orElseThrow(() -> new ResourceNotFoundException("Employee", "id", employeeId));
    }

    private void requireEmployeeExists(Long employeeId) {
        if (!employeeRepository.existsById(employeeId)) {
            throw new ResourceNotFoundException("Employee", "id", employeeId);
        }
    }

    private Attendance findAttendance(Long attendanceId) {
        return attendanceRepository.findById(attendanceId)
                .orElseThrow(() -> new ResourceNotFoundException("Attendance", "id", attendanceId));
    }

    private void validateCheckTimes(LocalTime checkIn, LocalTime checkOut) {
        if (checkIn != null && checkOut != null && !checkOut.isAfter(checkIn)) {
            throw new BadRequestException("Check-out time must be after check-in time.");
        }
    }

    private Double calculateHours(LocalTime checkIn, LocalTime checkOut) {
        if (checkIn == null || checkOut == null) return null;
        double hours = ChronoUnit.MINUTES.between(checkIn, checkOut) / 60.0;
        return Math.round(hours * 100.0) / 100.0;
    }

    private AttendanceSummaryResponse buildSummary(Employee employee, int year, int month) {
        validateYearMonth(year, month);

        List<Object[]> statusCounts = attendanceRepository
                .countByStatusForMonth(employee.getId(), year, month);

        Map<AttendanceStatus, Long> counts = new HashMap<>();
        for (Object[] row : statusCounts) {
            counts.put((AttendanceStatus) row[0], (Long) row[1]);
        }

        double totalHours = attendanceRepository
                .sumHoursWorkedForMonth(employee.getId(), year, month);

        long present   = counts.getOrDefault(AttendanceStatus.PRESENT,  0L);
        long absent    = counts.getOrDefault(AttendanceStatus.ABSENT,   0L);
        long halfDay   = counts.getOrDefault(AttendanceStatus.HALF_DAY, 0L);
        long onLeave   = counts.getOrDefault(AttendanceStatus.ON_LEAVE, 0L);
        long holiday   = counts.getOrDefault(AttendanceStatus.HOLIDAY,  0L);
        long totalWork = present + absent + halfDay + onLeave;

        return AttendanceSummaryResponse.builder()
                .employeeId(employee.getId())
                .employeeName(employee.getName())
                .year(year)
                .month(month)
                .totalWorkingDays(totalWork)
                .presentDays(present)
                .absentDays(absent)
                .halfDays(halfDay)
                .onLeaveDays(onLeave)
                .holidayDays(holiday)
                .totalHoursWorked(Math.round(totalHours * 100.0) / 100.0)
                .build();
    }

    private void validateYearMonth(int year, int month) {
        if (month < 1 || month > 12) {
            throw new BadRequestException("Month must be between 1 and 12.");
        }
        if (year < 2000 || year > LocalDate.now().getYear()) {
            throw new BadRequestException("Year must be between 2000 and the current year.");
        }
    }

    private AttendanceResponse toResponse(Attendance a) {
        AttendanceResponse.AttendanceResponseBuilder builder = AttendanceResponse.builder()
                .id(a.getId())
                .employeeId(a.getEmployee().getId())
                .employeeName(a.getEmployee().getName())
                .attendanceDate(a.getAttendanceDate())
                .checkInTime(a.getCheckInTime())
                .checkOutTime(a.getCheckOutTime())
                .hoursWorked(a.getHoursWorked())
                .status(a.getStatus())
                .notes(a.getNotes())
                .createdAt(a.getCreatedAt())
                .updatedAt(a.getUpdatedAt());

        if (a.getRecordedBy() != null) {
            builder.recordedById(a.getRecordedBy().getId())
                   .recordedByUsername(a.getRecordedBy().getUsername());
        }

        return builder.build();
    }
}
