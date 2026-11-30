package com.hrm.payroll.controller;

import org.springframework.security.access.prepost.PreAuthorize;

import com.hrm.payroll.dto.EmployeeDto;
import com.hrm.payroll.dto.PagedResponse;
import com.hrm.payroll.service.EmployeeService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.*;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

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

    private final EmployeeService employeeService;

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
            @RequestParam(defaultValue = "id") String sortBy) {

        Pageable pageable = PageRequest.of(page, size, Sort.by(sortBy));

        Page<EmployeeDto> employeePage =
                employeeService.getAllEmployees(pageable);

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
            @PathVariable Long id) {

        return ResponseEntity.ok(employeeService.getEmployeeById(id));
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
