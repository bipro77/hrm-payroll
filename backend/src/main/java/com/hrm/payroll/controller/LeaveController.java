package com.hrm.payroll.controller;

import com.hrm.payroll.dto.LeaveDraftAvailability;
import com.hrm.payroll.dto.LeaveDraftRequest;
import com.hrm.payroll.dto.LeaveDraftResponse;
import com.hrm.payroll.dto.LeaveRequest;
import com.hrm.payroll.dto.LeaveResponse;
import com.hrm.payroll.dto.LeaveReviewRequest;
import com.hrm.payroll.dto.PagedResponse;
import com.hrm.payroll.enums.LeaveStatus;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

/**
 * REST controller for the Leave module.
 *
 * Responsibilities:
 * - Exposes HTTP endpoints and delegates all business logic to {@link com.hrm.payroll.service.LeaveService}.
 * - Resolves the acting user from the JWT-backed {@link Authentication} so identity cannot be spoofed by the client.
 * - Enforces coarse role gates with method-level security; fine-grained ownership checks live in the service.
 *
 * Base path: /api/leaves
 */
@RestController
@RequestMapping("/api/leaves")
@RequiredArgsConstructor
public class LeaveController {

    private final com.hrm.payroll.service.LeaveService leaveService;
    private final com.hrm.payroll.service.LeaveDraftService leaveDraftService;

    // =========================================================================
    // DRAFT FROM A SENTENCE (AI)
    // =========================================================================

    /** Whether the form can offer to fill itself in from a sentence. */
    @GetMapping("/draft")
    public LeaveDraftAvailability draftAvailability() {
        return new LeaveDraftAvailability(leaveDraftService.isAvailable());
    }

    /**
     * Reads a sentence into form values. It saves nothing. A POST so the employee's words stay out
     * of URLs and access logs.
     */
    @PostMapping("/draft")
    public LeaveDraftResponse draftLeave(
            @Valid @RequestBody LeaveDraftRequest request,
            Authentication authentication) {
        return leaveDraftService.draft(authentication.getName(), request.text());
    }

    // =========================================================================
    // APPLY (employee self-service)
    // =========================================================================

    /**
     * Submits a new leave request for the authenticated employee.
     *
     * Why every authenticated role: any employee may apply for their own leave.
     * The applicant is taken from the JWT, never the request body, so a user
     * cannot file leave on another person's behalf.
     */
    @PostMapping
    public ResponseEntity<LeaveResponse> applyLeave(
            @Valid @RequestBody LeaveRequest request,
            Authentication authentication) {

        return ResponseEntity
                .status(HttpStatus.CREATED)
                .body(leaveService.applyLeave(authentication.getName(), request));
    }

    // =========================================================================
    // READ — MY LEAVES (employee self-service)
    // =========================================================================

    /**
     * Returns the authenticated employee's own leave history (newest first).
     *
     * Ownership is enforced in the service by resolving the user's linked
     * Employee profile, so no employeeId is accepted from the client.
     */
    @GetMapping("/my")
    public PagedResponse<LeaveResponse> getMyLeaves(
            @RequestParam(defaultValue = "0")  int page,
            @RequestParam(defaultValue = "10") int size,
            Authentication authentication) {

        Pageable pageable = PageRequest.of(page, size, Sort.by("appliedAt").descending());
        Page<LeaveResponse> result = leaveService.getMyLeaves(authentication.getName(), pageable);

        return toPagedResponse(result);
    }

    // =========================================================================
    // READ — ALL LEAVES (HR+, optional status filter)
    // =========================================================================

    /**
     * Returns all leave requests with an optional status filter.
     *
     * Why HR_MANAGER+: viewing every employee's leave is an HR operation.
     * Passing no status returns all leaves; passing PENDING/APPROVED/etc.
     * narrows the result via the repository, keeping filtering in the data layer.
     */
    @PreAuthorize("hasAnyRole('HR_MANAGER', 'ADMIN', 'SUPER_ADMIN')")
    @GetMapping
    public PagedResponse<LeaveResponse> getAllLeaves(
            @RequestParam(defaultValue = "0")  int page,
            @RequestParam(defaultValue = "10") int size,
            @RequestParam(required = false)    LeaveStatus status) {

        Pageable pageable = PageRequest.of(page, size, Sort.by("appliedAt").descending());
        Page<LeaveResponse> result = leaveService.getAllLeaves(status, pageable);

        return toPagedResponse(result);
    }

    // =========================================================================
    // READ — SINGLE LEAVE
    // =========================================================================

    /**
     * Returns one leave request by id.
     *
     * Access rule (enforced in service):
     * - EMPLOYEE: only their own leave.
     * - HR_MANAGER and above: any leave.
     */
    @GetMapping("/{id}")
    public ResponseEntity<LeaveResponse> getLeaveById(
            @PathVariable Long id,
            Authentication authentication) {

        return ResponseEntity.ok(leaveService.getLeaveById(id, authentication.getName()));
    }

    // =========================================================================
    // APPROVE (HR+)
    // =========================================================================

    /**
     * Approves a PENDING leave request.
     *
     * The reviewer identity is taken from the JWT and recorded on the leave.
     * The service rejects the call if the leave is not in PENDING status.
     */
    @PreAuthorize("hasAnyRole('HR_MANAGER', 'ADMIN', 'SUPER_ADMIN')")
    @PutMapping("/{id}/approve")
    public ResponseEntity<LeaveResponse> approveLeave(
            @PathVariable Long id,
            @Valid @RequestBody(required = false) LeaveReviewRequest request,
            Authentication authentication) {

        return ResponseEntity.ok(
                leaveService.approveLeave(id, authentication.getName(), orEmpty(request)));
    }

    // =========================================================================
    // REJECT (HR+)
    // =========================================================================

    /**
     * Rejects a PENDING leave request, optionally recording remarks.
     */
    @PreAuthorize("hasAnyRole('HR_MANAGER', 'ADMIN', 'SUPER_ADMIN')")
    @PutMapping("/{id}/reject")
    public ResponseEntity<LeaveResponse> rejectLeave(
            @PathVariable Long id,
            @Valid @RequestBody(required = false) LeaveReviewRequest request,
            Authentication authentication) {

        return ResponseEntity.ok(
                leaveService.rejectLeave(id, authentication.getName(), orEmpty(request)));
    }

    // =========================================================================
    // CANCEL (employee self-service)
    // =========================================================================

    /**
     * Cancels the authenticated employee's own PENDING leave request.
     *
     * The service verifies the leave belongs to the caller before cancelling,
     * so this endpoint is safe to expose to every authenticated role.
     */
    @PutMapping("/{id}/cancel")
    public ResponseEntity<LeaveResponse> cancelLeave(
            @PathVariable Long id,
            Authentication authentication) {

        return ResponseEntity.ok(leaveService.cancelLeave(id, authentication.getName()));
    }

    // =========================================================================
    // HELPERS
    // =========================================================================

    // Approve/reject bodies are optional; substitute an empty request so the
    // service can run without a NullPointerException when no remarks are sent.
    private LeaveReviewRequest orEmpty(LeaveReviewRequest request) {
        return request != null ? request : LeaveReviewRequest.builder().build();
    }

    private PagedResponse<LeaveResponse> toPagedResponse(Page<LeaveResponse> page) {
        return PagedResponse.<LeaveResponse>builder()
                .content(page.getContent())
                .page(page.getNumber())
                .size(page.getSize())
                .totalElements(page.getTotalElements())
                .totalPages(page.getTotalPages())
                .build();
    }
}
