package com.hrm.payroll.controller;

import org.springframework.security.access.prepost.PreAuthorize;

import com.hrm.payroll.dto.CreateAccountRequest;
import com.hrm.payroll.dto.EmployeeDto;
import com.hrm.payroll.dto.OnboardEmployeeRequest;
import com.hrm.payroll.dto.OnboardEmployeeResponse;
import com.hrm.payroll.service.EmployeeOnboardingService;
import com.hrm.payroll.dto.PagedResponse;
import com.hrm.payroll.entity.Role;
import com.hrm.payroll.enums.AuditAction;
import com.hrm.payroll.service.AuditService;
import com.hrm.payroll.service.EmployeeService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.*;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.Arrays;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * REST controller for Employee resource management.
 *
 * Responsibilities:
 * - Exposes CRUD endpoints
 * - Applies validation at API boundary
 * - Delegates business logic to service layer
 *
 * Security:
 * - Role-based access control enforced via method-level annotations
 * Base path: /api/employees
 */
@RestController
@RequestMapping("/api/employees")
@RequiredArgsConstructor
public class EmployeeController {

    // Authorities (ROLE_ prefix) of users who may read other people's employee records.
    private static final Set<String> PRIVILEGED_AUTHORITIES = Arrays.stream(Role.EMPLOYEE_WRITE_ROLES)
            .map(role -> Role.AUTHORITY_PREFIX + role)
            .collect(Collectors.toUnmodifiableSet());

    private final EmployeeService employeeService;
    private final EmployeeOnboardingService onboardingService;
    private final AuditService auditService;

    /** HR manager or above. An EMPLOYEE reading their own record is not audited. */
    private static boolean isPrivileged(Authentication authentication) {
        return authentication.getAuthorities().stream()
                .anyMatch(authority -> PRIVILEGED_AUTHORITIES.contains(authority.getAuthority()));
    }

    /**
     * Creates a new employee.
     *
     * Access:
     * - Restricted via security configuration
     */
    @PostMapping
    public ResponseEntity<EmployeeDto> createEmployee(
            @Valid @RequestBody EmployeeDto employeeDto) {

        return ResponseEntity.status(HttpStatus.CREATED).body(employeeService.createEmployee(employeeDto));
    }

    /**
     * Creates an employee and, optionally, their login account in one step.
     * The username is the employee's email. HR sets a temporary password that the employee must
     * replace at the first sign-in; no email is sent.
     *
     * Access: HR_MANAGER and above (a role above the caller's own cannot be assigned).
     */
    @PostMapping("/onboard")
    public ResponseEntity<OnboardEmployeeResponse> onboardEmployee(
            @Valid @RequestBody OnboardEmployeeRequest request) {

        return ResponseEntity.status(HttpStatus.CREATED).body(onboardingService.onboard(request));
    }

    /**
     * Creates a login account for an existing employee who has none (for example one added before
     * onboarding existed). The username is the employee's email; HR sets a temporary password.
     */
    @PostMapping("/{id}/account")
    public ResponseEntity<OnboardEmployeeResponse> createAccount(
            @PathVariable Long id,
            @Valid @RequestBody CreateAccountRequest request) {

        return ResponseEntity.status(HttpStatus.CREATED)
                .body(onboardingService.createAccount(id, request.getRole(), request.getTemporaryPassword()));
    }

    /** Sends a new invitation link to an employee who has not chosen a password yet. */
    @PostMapping("/{id}/invitation")
    public ResponseEntity<Void> resendInvitation(@PathVariable Long id) {
        onboardingService.resendInvitation(id);
        return ResponseEntity.noContent().build();
    }

    /**
     * Retrieves paginated employee list.
     * Access:
     * - SUPER_ADMIN / ADMIN / HR_MANAGER
     * Notes:
     * - Supports pagination and dynamic sorting
     */
    @PreAuthorize("hasAnyRole('HR_MANAGER', 'ADMIN', 'SUPER_ADMIN')")
    @GetMapping
    public PagedResponse<EmployeeDto> getEmployees(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "5") int size,
            @RequestParam(defaultValue = "id") String sortBy,
            @RequestParam(required = false) String search) {

        Pageable pageable = PageRequest.of(page, size, Sort.by(sortBy));

        Page<EmployeeDto> employeePage =
                employeeService.getAllEmployees(search, pageable);

        // The list includes salaries, and this endpoint is HR-only.
        auditService.recordRead(AuditAction.EMPLOYEE_LIST_VIEWED, "EMPLOYEE", null,
                "page=" + page + " size=" + size);

        return PagedResponse.<EmployeeDto>builder()
                .content(employeePage.getContent())
                .page(employeePage.getNumber())
                .size(employeePage.getSize())
                .totalElements(employeePage.getTotalElements())
                .totalPages(employeePage.getTotalPages())
                .build();
    }

    /**
     * Retrieves a single employee by ID.
     *
     * Access:
     * - SUPER_ADMIN / ADMIN / HR_MANAGER: any employee
     * - EMPLOYEE: only their own linked employee record
     */
    @PreAuthorize("hasAnyRole('HR_MANAGER', 'ADMIN', 'SUPER_ADMIN') or @employeeAccess.isOwnRecord(#id, authentication)")
    @GetMapping("/{id}")
    public ResponseEntity<EmployeeDto> getEmployee(
            @PathVariable Long id,
            Authentication authentication) {

        EmployeeDto employee = employeeService.getEmployeeById(id);

        if (isPrivileged(authentication)) {
            auditService.recordRead(AuditAction.EMPLOYEE_VIEWED, "EMPLOYEE", String.valueOf(id), null);
        }

        return ResponseEntity.ok(employee);
    }

    /**
     * Updates an existing employee.
     *
     * Access:
     * - SUPER_ADMIN / ADMIN / HR_MANAGER
     */
    @PutMapping("/{id}")
    public ResponseEntity<EmployeeDto> updateEmployee(
            @PathVariable Long id,
            @Valid @RequestBody EmployeeDto employeeDto) {

        return ResponseEntity.ok(
                employeeService.updateEmployee(id, employeeDto)
        );
    }

    /**
     * Deletes an employee.
     *
     * Access:
     * - SUPER_ADMIN / ADMIN
     *
     * Returns:
     * - 204 No Content on success
     */
    @DeleteMapping("/{id}")
    public ResponseEntity<Void> deleteEmployee(
            @PathVariable Long id) {

        employeeService.deleteEmployee(id);
        return ResponseEntity.noContent().build();
    }
}
