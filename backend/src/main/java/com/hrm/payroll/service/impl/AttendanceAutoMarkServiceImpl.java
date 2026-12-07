package com.hrm.payroll.service.impl;

import com.hrm.payroll.dto.AutoMarkResult;
import com.hrm.payroll.entity.Attendance;
import com.hrm.payroll.entity.Employee;
import com.hrm.payroll.enums.AttendanceStatus;
import com.hrm.payroll.enums.AuditAction;
import com.hrm.payroll.exception.BadRequestException;
import com.hrm.payroll.repository.AttendanceRepository;
import com.hrm.payroll.repository.EmployeeRepository;
import com.hrm.payroll.repository.LeaveRepository;
import com.hrm.payroll.service.AttendanceAutoMarkService;
import com.hrm.payroll.service.AuditService;
import com.hrm.payroll.service.LeaveDayCalculator;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Without this, a day nobody checked in on leaves no trace: the person is neither present nor
 * absent, so absence lists, summaries and the payroll deduction all miss it. The nightly job turns
 * "no record" into an explicit ABSENT (or ON_LEAVE) record that HR can still correct.
 */
@Slf4j
@Service
@RequiredArgsConstructor
@Transactional
public class AttendanceAutoMarkServiceImpl implements AttendanceAutoMarkService {

    static final String NOTE_ABSENT = "Auto-marked: no attendance recorded";
    static final String NOTE_ON_LEAVE = "Auto-marked: approved leave";

    private final AttendanceRepository attendanceRepository;
    private final EmployeeRepository employeeRepository;
    private final LeaveRepository leaveRepository;
    private final LeaveDayCalculator dayCalculator;
    private final AuditService auditService;

    @Override
    public AutoMarkResult markMissingAttendance(LocalDate date) {
        if (!date.isBefore(LocalDate.now())) {
            throw new BadRequestException(
                    "Only a day that has finished can be marked. Choose a date before today.");
        }
        if (!dayCalculator.isWorkingDay(date)) {
            return new AutoMarkResult(date, 0, 0);
        }

        List<Employee> withoutRecord = employeeRepository.findWithoutAttendanceOn(date);
        Set<Long> onLeave = new HashSet<>(leaveRepository.findEmployeeIdsOnApprovedLeave(date));

        List<Attendance> toSave = new ArrayList<>();
        int absent = 0;
        int leave = 0;
        for (Employee employee : withoutRecord) {
            if (date.isBefore(joinedOn(employee))) {
                continue;
            }
            boolean onApprovedLeave = onLeave.contains(employee.getId());
            toSave.add(Attendance.builder()
                    .employee(employee)
                    .attendanceDate(date)
                    .status(onApprovedLeave ? AttendanceStatus.ON_LEAVE : AttendanceStatus.ABSENT)
                    .notes(onApprovedLeave ? NOTE_ON_LEAVE : NOTE_ABSENT)
                    .build());
            if (onApprovedLeave) {
                leave++;
            } else {
                absent++;
            }
        }

        if (toSave.isEmpty()) {
            return new AutoMarkResult(date, 0, 0);
        }

        attendanceRepository.saveAll(toSave);
        auditService.record(AuditAction.ATTENDANCE_AUTO_MARKED, "ATTENDANCE", date.toString(),
                "date=" + date + " absent=" + absent + " onLeave=" + leave);
        log.info("Auto-marked attendance for {}: {} absent, {} on leave", date, absent, leave);
        return new AutoMarkResult(date, absent, leave);
    }

    /** Records created before joining dates existed fall back to the day the record was created. */
    private static LocalDate joinedOn(Employee employee) {
        if (employee.getJoiningDate() != null) {
            return employee.getJoiningDate();
        }
        return employee.getCreatedAt() != null ? employee.getCreatedAt().toLocalDate() : LocalDate.MIN;
    }
}
