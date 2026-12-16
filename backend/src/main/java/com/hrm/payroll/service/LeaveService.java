package com.hrm.payroll.service;

import com.hrm.payroll.dto.LeaveBalance;
import com.hrm.payroll.dto.LeaveRequest;
import com.hrm.payroll.dto.LeaveResponse;
import com.hrm.payroll.dto.LeaveReviewRequest;
import com.hrm.payroll.enums.LeaveStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

import java.util.List;

public interface LeaveService {

    LeaveResponse applyLeave(String username, LeaveRequest request);

    LeaveResponse approveLeave(Long leaveId, String reviewerUsername, LeaveReviewRequest request);

    LeaveResponse rejectLeave(Long leaveId, String reviewerUsername, LeaveReviewRequest request);

    LeaveResponse cancelLeave(Long leaveId, String username);

    Page<LeaveResponse> getMyLeaves(String username, Pageable pageable);

    // Optional status filter: when null, returns all leaves regardless of status
    Page<LeaveResponse> getAllLeaves(LeaveStatus status, Pageable pageable);

    LeaveResponse getLeaveById(Long leaveId, String username);

    /** The caller's balance in one year for every leave type that has a yearly allowance. */
    List<LeaveBalance> getMyBalance(String username, int year);
}
