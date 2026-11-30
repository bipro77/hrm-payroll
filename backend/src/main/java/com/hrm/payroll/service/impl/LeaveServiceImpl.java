package com.hrm.payroll.service.impl;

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
import com.hrm.payroll.exception.ResourceNotFoundException;
import com.hrm.payroll.repository.LeaveRepository;
import com.hrm.payroll.repository.UserRepository;
import com.hrm.payroll.service.LeaveService;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;

@Service
@RequiredArgsConstructor
@Transactional
public class LeaveServiceImpl implements LeaveService {

    private final LeaveRepository leaveRepository;
    private final UserRepository  userRepository;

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

        return toResponse(leaveRepository.save(leave));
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

        return toResponse(leaveRepository.save(leave));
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

        return toResponse(leaveRepository.save(leave));
    }

    // ==============================
    // CANCEL
    // ==============================

    @Override
    public LeaveResponse cancelLeave(Long leaveId, String username) {
        Leave leave = findLeave(leaveId);

        User user = findUser(username);
        Employee employee = requireEmployee(user);

        if (!leave.getEmployee().getId().equals(employee.getId())) {
            throw new AccessDeniedException("You can only cancel your own leave requests");
        }

        requirePending(leave);

        leave.setStatus(LeaveStatus.CANCELLED);
        return toResponse(leaveRepository.save(leave));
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
    // PRIVATE HELPERS
    // ==============================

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
     * stacked on top of one still waiting for review. Types with no allowance (UNPAID)
     * are not capped. A request that spans two years is checked against each year.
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

            long requested = daysWithin(request.getStartDate(), request.getEndDate(), firstDay, lastDay);
            long used = leaveRepository
                    .findActiveLeavesOfTypeOverlapping(employee.getId(), type, firstDay, lastDay)
                    .stream()
                    .mapToLong(l -> daysWithin(l.getStartDate(), l.getEndDate(), firstDay, lastDay))
                    .sum();

            if (used + requested > allowance) {
                throw new BadRequestException(String.format(
                        "Insufficient %s balance for %d: %d of %d days already taken or pending, %d requested",
                        type.getDisplayName(), year, used, allowance, requested));
            }
        }
    }

    /** Inclusive calendar days of [start, end] that fall inside [windowStart, windowEnd]. */
    private long daysWithin(LocalDate start, LocalDate end, LocalDate windowStart, LocalDate windowEnd) {
        LocalDate from = start.isAfter(windowStart) ? start : windowStart;
        LocalDate to = end.isBefore(windowEnd) ? end : windowEnd;
        return from.isAfter(to) ? 0 : ChronoUnit.DAYS.between(from, to) + 1;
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
