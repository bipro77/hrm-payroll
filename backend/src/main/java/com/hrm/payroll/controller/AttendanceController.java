package com.hrm.payroll.controller;

import com.hrm.payroll.dto.AttendanceRequest;
import com.hrm.payroll.dto.AutoMarkResult;
import com.hrm.payroll.service.AttendanceAutoMarkService;
import com.hrm.payroll.dto.AttendanceResponse;
import com.hrm.payroll.dto.AttendanceSummaryResponse;
import com.hrm.payroll.dto.PagedResponse;
import com.hrm.payroll.enums.AttendanceStatus;
import com.hrm.payroll.service.AttendanceService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.Map;

/**
 * REST controller for the Attendance module.
 *
 * Responsibilities:
 * - Exposes HTTP endpoints and delegates all business logic to {@link AttendanceService}.
 * - Resolves the acting user from the JWT-backed {@link Authentication} so a user
 *   can only check in / out and view records as themselves.
 * - Gates HR-only operations with method-level security; self-service endpoints are
 *   open to every authenticated role and scoped to the caller inside the service.
 *
 * Base path: /api/attendance
 */
@RestController
@RequestMapping("/api/attendance")
@RequiredArgsConstructor
public class AttendanceController {

    private final AttendanceService attendanceService;
    private final AttendanceAutoMarkService autoMarkService;

    // =========================================================================
    // CHECK IN (employee self-service)
    // =========================================================================

    /**
     * Records today's check-in for the authenticated employee.
     *
     * Returns 201 because a new attendance record is created. The service
     * rejects a second check-in for the same day.
     */
    @PostMapping("/check-in")
    public ResponseEntity<AttendanceResponse> checkIn(Authentication authentication) {
        return ResponseEntity
                .status(HttpStatus.CREATED)
                .body(attendanceService.checkIn(authentication.getName()));
    }

    // =========================================================================
    // CHECK OUT (employee self-service)
    // =========================================================================

    /**
     * Records today's check-out for the authenticated employee.
     *
     * PUT (not POST) because it updates the existing record created at check-in,
     * computing hours worked. The frontend calls this with PUT.
     */
    @PutMapping("/check-out")
    public ResponseEntity<AttendanceResponse> checkOut(Authentication authentication) {
        return ResponseEntity.ok(attendanceService.checkOut(authentication.getName()));
    }

    // =========================================================================
    // READ — MY ATTENDANCE (employee self-service)
    // =========================================================================

    /**
     * Returns the authenticated employee's own attendance with optional
     * date-range and status filters. Records are scoped to the caller in the service.
     */
    @GetMapping("/my")
    public PagedResponse<AttendanceResponse> getMyAttendance(
            @RequestParam(defaultValue = "0")  int page,
            @RequestParam(defaultValue = "10") int size,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(required = false) AttendanceStatus status,
            Authentication authentication) {

        Pageable pageable = PageRequest.of(page, size, Sort.by("attendanceDate").descending());
        Page<AttendanceResponse> result =
                attendanceService.getMyAttendance(authentication.getName(), from, to, status, pageable);

        return toPagedResponse(result);
    }

    // =========================================================================
    // READ — MY SUMMARY (employee self-service)
    // =========================================================================

    /**
     * Returns the authenticated employee's monthly attendance summary.
     */
    @GetMapping("/my/summary")
    public ResponseEntity<AttendanceSummaryResponse> getMySummary(
            @RequestParam int year,
            @RequestParam int month,
            Authentication authentication) {

        return ResponseEntity.ok(
                attendanceService.getMySummary(authentication.getName(), year, month));
    }

    // =========================================================================
    // READ — ALL ATTENDANCE (HR+)
    // =========================================================================

    /**
     * Returns all employees' attendance with an optional date-range filter.
     *
     * Why HR_MANAGER+: viewing the whole company's attendance is an HR operation.
     */
    @PreAuthorize("hasAnyRole('HR_MANAGER', 'ADMIN', 'SUPER_ADMIN')")
    @GetMapping
    public PagedResponse<AttendanceResponse> getAllAttendance(
            @RequestParam(defaultValue = "0")  int page,
            @RequestParam(defaultValue = "10") int size,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {

        Pageable pageable = PageRequest.of(page, size, Sort.by("attendanceDate").descending());
        Page<AttendanceResponse> result = attendanceService.getAllAttendance(from, to, pageable);

        return toPagedResponse(result);
    }

    // =========================================================================
    // READ — EMPLOYEE ATTENDANCE (HR+)
    // =========================================================================

    /**
     * Returns a specific employee's attendance with optional date-range and status filters.
     */
    @PreAuthorize("hasAnyRole('HR_MANAGER', 'ADMIN', 'SUPER_ADMIN')")
    @GetMapping("/employee/{employeeId}")
    public PagedResponse<AttendanceResponse> getEmployeeAttendance(
            @PathVariable Long employeeId,
            @RequestParam(defaultValue = "0")  int page,
            @RequestParam(defaultValue = "10") int size,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(required = false) AttendanceStatus status) {

        Pageable pageable = PageRequest.of(page, size, Sort.by("attendanceDate").descending());
        Page<AttendanceResponse> result =
                attendanceService.getEmployeeAttendance(employeeId, from, to, status, pageable);

        return toPagedResponse(result);
    }

    // =========================================================================
    // READ — EMPLOYEE SUMMARY (HR+)
    // =========================================================================

    /**
     * Returns the monthly attendance summary for any employee.
     */
    @PreAuthorize("hasAnyRole('HR_MANAGER', 'ADMIN', 'SUPER_ADMIN')")
    @GetMapping("/employee/{employeeId}/summary")
    public ResponseEntity<AttendanceSummaryResponse> getEmployeeSummary(
            @PathVariable Long employeeId,
            @RequestParam int year,
            @RequestParam int month) {

        return ResponseEntity.ok(attendanceService.getEmployeeSummary(employeeId, year, month));
    }

    // =========================================================================
    // OVERRIDE / CREATE (HR+)
    // =========================================================================

    /**
     * Creates an attendance record for an employee on a given date.
     *
     * Used by HR for back-filling or correcting records. The acting admin is
     * taken from the JWT and stored as the recorder for audit purposes.
     * Returns 201 because a new record is created; the service rejects duplicates.
     */
    @PreAuthorize("hasAnyRole('HR_MANAGER', 'ADMIN', 'SUPER_ADMIN')")
    @PostMapping("/employee/{employeeId}/override")
    public ResponseEntity<AttendanceResponse> overrideAttendance(
            @PathVariable Long employeeId,
            @Valid @RequestBody AttendanceRequest request,
            Authentication authentication) {

        return ResponseEntity
                .status(HttpStatus.CREATED)
                .body(attendanceService.overrideAttendance(employeeId, request, authentication.getName()));
    }

    // =========================================================================
    // MARK MISSING DAYS (HR+)
    // =========================================================================

    /**
     * Records ABSENT (or ON_LEAVE) for everyone who has no attendance on a finished working day.
     * The same thing runs every night; use this for a day the job missed. Safe to repeat.
     */
    @PreAuthorize("hasAnyRole('HR_MANAGER', 'ADMIN', 'SUPER_ADMIN')")
    @PostMapping("/mark-absent")
    public ResponseEntity<AutoMarkResult> markAbsent(
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date) {

        return ResponseEntity.ok(autoMarkService.markMissingAttendance(date));
    }

    // =========================================================================
    // UPDATE (HR+)
    // =========================================================================

    /**
     * Updates an existing attendance record. Only the supplied fields are changed;
     * hours worked is recalculated when both check-in and check-out times are present.
     */
    @PreAuthorize("hasAnyRole('HR_MANAGER', 'ADMIN', 'SUPER_ADMIN')")
    @PutMapping("/{id}")
    public ResponseEntity<AttendanceResponse> updateAttendance(
            @PathVariable Long id,
            @Valid @RequestBody AttendanceRequest request,
            Authentication authentication) {

        return ResponseEntity.ok(
                attendanceService.updateAttendance(id, request, authentication.getName()));
    }

    // =========================================================================
    // DASHBOARD STAT (HR+)
    // =========================================================================

    /**
     * Returns the number of employees marked present (or half-day) today.
     * Backs the "Present Today" tile on the HR dashboard.
     */
    @PreAuthorize("hasAnyRole('HR_MANAGER', 'ADMIN', 'SUPER_ADMIN')")
    @GetMapping("/today/count")
    public ResponseEntity<Map<String, Long>> countPresentToday() {
        return ResponseEntity.ok(Map.of("count", attendanceService.countPresentToday()));
    }

    // =========================================================================
    // HELPERS
    // =========================================================================

    private PagedResponse<AttendanceResponse> toPagedResponse(Page<AttendanceResponse> page) {
        return PagedResponse.<AttendanceResponse>builder()
                .content(page.getContent())
                .page(page.getNumber())
                .size(page.getSize())
                .totalElements(page.getTotalElements())
                .totalPages(page.getTotalPages())
                .build();
    }
}
