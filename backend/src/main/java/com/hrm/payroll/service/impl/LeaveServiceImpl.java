package com.hrm.payroll.service.impl;

import com.hrm.payroll.dto.LeaveBalance;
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
import com.hrm.payroll.enums.NotificationType;
import com.hrm.payroll.service.NotificationService;
import com.hrm.payroll.exception.BadRequestException;
import com.hrm.payroll.exception.ResourceNotFoundException;
import com.hrm.payroll.repository.EmployeeRepository;
import com.hrm.payroll.repository.LeaveRepository;
import com.hrm.payroll.repository.UserRepository;
import com.hrm.payroll.service.AuditService;
import com.hrm.payroll.service.LeaveDayCalculator;
import com.hrm.payroll.service.LeaveService;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.List;
import java.util.Arrays;
import java.time.LocalDateTime;

@Service
@RequiredArgsConstructor
@Transactional
public class LeaveServiceImpl implements LeaveService {

    private final LeaveRepository     leaveRepository;
    private final UserRepository      userRepository;
    private final EmployeeRepository  employeeRepository;
    private final AuditService        auditService;
    private final LeaveDayCalculator  dayCalculator;
    private final NotificationService notifications;

    // ==============================
    // APPLY
    // ==============================

    @Override
    public LeaveResponse applyLeave(String username, LeaveRequest request) {
        User user = findUser(username);
        Employee employee = requireEmployee(user);

        if (request.getEndDate().isBefore(request.getStartDate())) {
            throw new BadRequestException("End date cannot be before start date");
        }

        if (dayCalculator.workingDays(request.getStartDate(), request.getEndDate()) == 0) {
            throw new BadRequestException(
                    "The requested dates contain no working days (only weekends or holidays)");
        }

        // Serialise this employee's applications: the checks below read and then insert, so two
        // simultaneous requests could otherwise both pass and overspend the balance.
        employeeRepository.findByIdForUpdate(employee.getId())
                .orElseThrow(() -> new ResourceNotFoundException("Employee", "id", employee.getId()));

        if (leaveRepository.existsOverlappingLeave(employee.getId(), request.getStartDate(), request.getEndDate())) {
            throw new BadRequestException(
                    "A pending or approved leave already exists overlapping with the requested dates");
        }

        enforceYearlyBalance(employee, request);

        Leave leave = Leave.builder()
                .employee(employee)
                .leaveType(request.getLeaveType())
                .startDate(request.getStartDate())
                .endDate(request.getEndDate())
                .reason(request.getReason())
                .build();

        Leave saved = leaveRepository.save(leave);
        notifyReviewers(saved, user);
        return toResponse(saved);
    }

    // ==============================
    // APPROVE
    // ==============================

    @Override
    public LeaveResponse approveLeave(Long leaveId, String reviewerUsername, LeaveReviewRequest request) {
        Leave leave = findLeave(leaveId);
        requirePending(leave);

        User reviewer = findUser(reviewerUsername);
        assertNotOwnLeave(leave, reviewer);
        leave.setStatus(LeaveStatus.APPROVED);
        leave.setReviewedBy(reviewer);
        leave.setReviewedAt(LocalDateTime.now());
        leave.setReviewRemarks(request.getRemarks());

        Leave saved = leaveRepository.save(leave);
        notifyApplicant(saved, NotificationType.LEAVE_APPROVED, "Leave approved", "was approved");
        return toResponse(saved);
    }

    // ==============================
    // REJECT
    // ==============================

    @Override
    public LeaveResponse rejectLeave(Long leaveId, String reviewerUsername, LeaveReviewRequest request) {
        Leave leave = findLeave(leaveId);
        requirePending(leave);

        User reviewer = findUser(reviewerUsername);
        assertNotOwnLeave(leave, reviewer);
        leave.setStatus(LeaveStatus.REJECTED);
        leave.setReviewedBy(reviewer);
        leave.setReviewedAt(LocalDateTime.now());
        leave.setReviewRemarks(request.getRemarks());

        Leave saved = leaveRepository.save(leave);
        notifyApplicant(saved, NotificationType.LEAVE_REJECTED, "Leave not approved", "was not approved");
        return toResponse(saved);
    }

    // ==============================
    // CANCEL
    // ==============================

    @Override
    public LeaveResponse cancelLeave(Long leaveId, String username) {
        Leave leave = findLeave(leaveId);
        User user = findUser(username);

        Employee own = user.getEmployee();
        boolean isOwner = own != null && own.getId().equals(leave.getEmployee().getId());

        if (isOwner) {
            // Employees can withdraw a pending request, or an approved one that has not started.
            boolean pending = leave.getStatus() == LeaveStatus.PENDING;
            boolean approvedNotStarted = leave.getStatus() == LeaveStatus.APPROVED
                    && leave.getStartDate().isAfter(LocalDate.now());
            if (!pending && !approvedNotStarted) {
                throw new BadRequestException(
                        "You can cancel a pending leave, or an approved leave that has not started yet."
                                + " Current status: " + leave.getStatus());
            }
        } else if (user.getRole().isAtLeast(Role.HR_MANAGER)) {
            // HR can cancel someone else's pending or approved leave, for example to correct a mistake.
            if (leave.getStatus() != LeaveStatus.PENDING && leave.getStatus() != LeaveStatus.APPROVED) {
                throw new BadRequestException(
                        "Only a pending or approved leave can be cancelled. Current status: " + leave.getStatus());
            }
        } else {
            throw new AccessDeniedException("You can only cancel your own leave requests");
        }

        LeaveStatus previous = leave.getStatus();
        leave.setStatus(LeaveStatus.CANCELLED);
        Leave saved = leaveRepository.save(leave);

        // The days go back to the balance on their own: only pending and approved leave is counted.
        auditService.record(AuditAction.LEAVE_CANCELLED, "Leave", String.valueOf(saved.getId()),
                "Cancelled " + previous + " " + saved.getLeaveType() + " leave "
                        + saved.getStartDate() + " to " + saved.getEndDate()
                        + " of employee " + saved.getEmployee().getId());
        return toResponse(saved);
    }

    // ==============================
    // READ — MY LEAVES
    // ==============================

    @Override
    @Transactional(readOnly = true)
    public Page<LeaveResponse> getMyLeaves(String username, Pageable pageable) {
        User user = findUser(username);
        Employee employee = requireEmployee(user);
        return leaveRepository.findByEmployee_Id(employee.getId(), pageable).map(this::toResponse);
    }

    // ==============================
    // READ — ALL LEAVES (HR+)
    // ==============================

    @Override
    @Transactional(readOnly = true)
    public Page<LeaveResponse> getAllLeaves(LeaveStatus status, Pageable pageable) {
        Page<Leave> leaves = (status != null)
                ? leaveRepository.findByStatus(status, pageable)
                : leaveRepository.findAll(pageable);
        return leaves.map(this::toResponse);
    }

    // ==============================
    // READ — SINGLE LEAVE
    // ==============================

    @Override
    @Transactional(readOnly = true)
    public LeaveResponse getLeaveById(Long leaveId, String username) {
        Leave leave = findLeave(leaveId);
        User user = findUser(username);

        boolean isHrOrAbove = user.getRole().isAtLeast(Role.HR_MANAGER);
        if (!isHrOrAbove) {
            Employee employee = requireEmployee(user);
            if (!leave.getEmployee().getId().equals(employee.getId())) {
                throw new AccessDeniedException("You can only view your own leave requests");
            }
        }

        return toResponse(leave);
    }

    // ==============================
    // READ — MY BALANCE
    // ==============================

    @Override
    @Transactional(readOnly = true)
    public List<LeaveBalance> getMyBalance(String username, int year) {
        Employee employee = requireEmployee(findUser(username));
        return Arrays.stream(LeaveType.values())
                .filter(type -> type.getDefaultDaysPerYear() > 0)
                .map(type -> new LeaveBalance(type, type.getDefaultDaysPerYear(),
                        daysUsed(employee.getId(), type, year)))
                .toList();
    }

    // ==============================
    // PRIVATE HELPERS
    // ==============================

    /** Tells everyone who can review leave, except the applicant, that a request is waiting. */
    private void notifyReviewers(Leave leave, User applicant) {
        List<Role> reviewerRoles = Arrays.stream(Role.values()).filter(r -> r.isAtLeast(Role.HR_MANAGER)).toList();
        List<Long> reviewers = userRepository.findByRoleInAndActiveTrue(reviewerRoles).stream()
                .map(User::getId)
                .filter(id -> !id.equals(applicant.getId()))
                .toList();
        notifications.notify(reviewers, NotificationType.LEAVE_REQUESTED, "New leave request",
                leave.getEmployee().getName() + " asked for " + describe(leave) + ".", "/leaves");
    }

    /** Tells the person who applied what was decided. An employee with no account has no one to tell. */
    private void notifyApplicant(Leave leave, NotificationType type, String title, String outcome) {
        userRepository.findByEmployee_Id(leave.getEmployee().getId()).ifPresent(applicant ->
                notifications.notify(List.of(applicant.getId()), type, title,
                        "Your " + describe(leave) + " " + outcome + ".", "/my-leaves"));
    }

    private static String describe(Leave leave) {
        String type = leave.getLeaveType().name().toLowerCase().replace('_', ' ');
        return leave.getStartDate().equals(leave.getEndDate())
                ? type + " leave on " + leave.getStartDate()
                : type + " leave from " + leave.getStartDate() + " to " + leave.getEndDate();
    }

    private User findUser(String username) {
        return userRepository.findByUsername(username)
                .orElseThrow(() -> new ResourceNotFoundException("User", "username", username));
    }

    private Leave findLeave(Long leaveId) {
        return leaveRepository.findById(leaveId)
                .orElseThrow(() -> new ResourceNotFoundException("Leave", "id", leaveId));
    }

    private Employee requireEmployee(User user) {
        if (user.getEmployee() == null) {
            throw new BadRequestException("Your account is not linked to an employee profile");
        }
        return user.getEmployee();
    }

    /**
     * A reviewer must not decide their own request. Without this, an HR manager or
     * admin whose account is linked to an employee record could approve their own leave.
     */
    private void assertNotOwnLeave(Leave leave, User reviewer) {
        Employee reviewerEmployee = reviewer.getEmployee();
        if (reviewerEmployee != null
                && reviewerEmployee.getId().equals(leave.getEmployee().getId())) {
            throw new AccessDeniedException("You cannot review your own leave request");
        }
    }

    /**
     * Rejects a request that would take the employee over the yearly allowance for
     * that leave type. PENDING and APPROVED leaves both count, so a request cannot be
     * stacked on top of one still waiting for review. Only working days count: weekends and
     * holidays do not use up balance. Types with no allowance (UNPAID) are not capped.
     * A request that spans two years is checked against each year.
     */
    private void enforceYearlyBalance(Employee employee, LeaveRequest request) {
        LeaveType type = request.getLeaveType();
        int allowance = type.getDefaultDaysPerYear();
        if (allowance <= 0) {
            return;
        }

        for (int year = request.getStartDate().getYear(); year <= request.getEndDate().getYear(); year++) {
            LocalDate firstDay = LocalDate.of(year, 1, 1);
            LocalDate lastDay = LocalDate.of(year, 12, 31);

            long requested = dayCalculator.workingDaysWithin(
                    request.getStartDate(), request.getEndDate(), firstDay, lastDay);
            long used = daysUsed(employee.getId(), type, year);

            if (used + requested > allowance) {
                throw new BadRequestException(String.format(
                        "Insufficient %s balance for %d: %d of %d days already taken or pending, %d requested",
                        type.getDisplayName(), year, used, allowance, requested));
            }
        }
    }

    /** Working days of one type already taken or waiting for review in a year. */
    private long daysUsed(Long employeeId, LeaveType type, int year) {
        LocalDate firstDay = LocalDate.of(year, 1, 1);
        LocalDate lastDay = LocalDate.of(year, 12, 31);
        return leaveRepository
                .findActiveLeavesOfTypeOverlapping(employeeId, type, firstDay, lastDay)
                .stream()
                .mapToLong(l -> dayCalculator.workingDaysWithin(
                        l.getStartDate(), l.getEndDate(), firstDay, lastDay))
                .sum();
    }

    private void requirePending(Leave leave) {
        if (leave.getStatus() != LeaveStatus.PENDING) {
            throw new BadRequestException(
                    "This action requires the leave to be in PENDING status. Current status: " + leave.getStatus());
        }
    }

    private LeaveResponse toResponse(Leave leave) {
        LeaveResponse.LeaveResponseBuilder builder = LeaveResponse.builder()
                .id(leave.getId())
                .employeeId(leave.getEmployee().getId())
                .employeeName(leave.getEmployee().getName())
                .leaveType(leave.getLeaveType())
                .startDate(leave.getStartDate())
                .endDate(leave.getEndDate())
                .reason(leave.getReason())
                .status(leave.getStatus())
                .appliedAt(leave.getAppliedAt())
                .reviewRemarks(leave.getReviewRemarks())
                .reviewedAt(leave.getReviewedAt());

        if (leave.getReviewedBy() != null) {
            builder.reviewedById(leave.getReviewedBy().getId())
                   .reviewedByUsername(leave.getReviewedBy().getUsername());
        }

        return builder.build();
    }
}
