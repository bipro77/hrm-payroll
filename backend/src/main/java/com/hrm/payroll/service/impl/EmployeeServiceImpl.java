package com.hrm.payroll.service.impl;

import com.hrm.payroll.dto.EmployeeDto;
import com.hrm.payroll.entity.Employee;
import com.hrm.payroll.entity.User;
import com.hrm.payroll.repository.UserRepository;
import com.hrm.payroll.enums.AuditAction;
import com.hrm.payroll.exception.ResourceNotFoundException;
import com.hrm.payroll.repository.EmployeeRepository;
import com.hrm.payroll.service.AuditService;
import com.hrm.payroll.service.EmployeeService;
import com.hrm.payroll.service.ReportingLine;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Transactional
public class EmployeeServiceImpl implements EmployeeService {

    private final EmployeeRepository employeeRepository;
    private final UserRepository userRepository;
    private final AuditService auditService;
    private final ReportingLine reportingLine;

    // ==============================
    // ✅ CREATE
    // ==============================

    @Override
    public EmployeeDto createEmployee(EmployeeDto dto) {

        // Never trust a client-supplied primary key — Hibernate generates the id.
        Employee employee = Employee.builder()
                .name(dto.getName())
                .email(dto.getEmail())
                .department(dto.getDepartment())
                .designation(dto.getDesignation())
                .salary(dto.getSalary())
                .joiningDate(dto.getJoiningDate() != null ? dto.getJoiningDate() : LocalDate.now())
                .manager(dto.getManagerId() != null ? reportingLine.resolveManager(null, dto.getManagerId()) : null)
                .build();

        Employee saved = employeeRepository.save(employee);
        return mapToDto(saved);
    }

    // ==============================
    // 📄 READ ALL (PAGINATION)
    // ==============================

    @Override
    @Transactional(readOnly = true)
    public Page<EmployeeDto> getAllEmployees(String search, Pageable pageable) {

        String term = search == null ? "" : search.trim();
        Page<Employee> page = term.isEmpty()
                ? employeeRepository.findAll(pageable)
                : employeeRepository
                        .findByNameContainingIgnoreCaseOrEmailContainingIgnoreCaseOrDepartmentContainingIgnoreCase(
                                term, term, term, pageable);

        // One query for the whole page, not one per employee.
        Map<Long, User> accounts = userRepository
                .findByEmployee_IdIn(page.getContent().stream().map(Employee::getId).toList())
                .stream()
                .collect(Collectors.toMap(u -> u.getEmployee().getId(), Function.identity()));

        return page.map(e -> {
            EmployeeDto dto = mapToDto(e);
            User account = accounts.get(e.getId());
            dto.setHasAccount(account != null);
            dto.setInvitationPending(account != null && !account.isPasswordSet());
            return dto;
        });
    }

    // ==============================
    // 🔍 READ ONE
    // ==============================

    @Override
    @Transactional(readOnly = true)
    public EmployeeDto getEmployeeById(Long id) {

        return employeeRepository.findById(id)
                .map(this::mapToDto)
                .orElseThrow(() ->
                        new ResourceNotFoundException("Employee", "id", id));
    }

    // ==============================
    // 🔄 UPDATE
    // ==============================

    @Override
    public EmployeeDto updateEmployee(Long id, EmployeeDto dto) {

        Employee employee = employeeRepository.findById(id)
                .orElseThrow(() ->
                        new ResourceNotFoundException("Employee", "id", id));

        updateEntity(employee, dto);

        return mapToDto(employeeRepository.save(employee));
    }

    // ==============================
    // ❌ DELETE
    // ==============================

    @Override
    public void deleteEmployee(Long id) {

        if (!employeeRepository.existsById(id)) {
            throw new ResourceNotFoundException("Employee", "id", id);
        }

        auditService.record(AuditAction.EMPLOYEE_DELETED, "EMPLOYEE", String.valueOf(id), null);
        employeeRepository.deleteById(id);
    }

    // ==============================
    // 🔁 MAPPING METHODS
    // ==============================

    private EmployeeDto mapToDto(Employee employee) {
        return EmployeeDto.builder()
                .id(employee.getId())
                .name(employee.getName())
                .email(employee.getEmail())
                .department(employee.getDepartment())
                .designation(employee.getDesignation())
                .salary(employee.getSalary())
                .joiningDate(employee.getJoiningDate())
                .managerId(employee.getManager() != null ? employee.getManager().getId() : null)
                .build();
    }

    private void updateEntity(Employee employee, EmployeeDto dto) {
        employee.setName(dto.getName());
        employee.setEmail(dto.getEmail());
        employee.setDepartment(dto.getDepartment());
        employee.setDesignation(dto.getDesignation());
        employee.setSalary(dto.getSalary());
        if (dto.getJoiningDate() != null) {
            employee.setJoiningDate(dto.getJoiningDate());
        }
        // An edit sends the whole record, so leaving the manager out means "nobody".
        employee.setManager(dto.getManagerId() != null
                ? reportingLine.resolveManager(employee.getId(), dto.getManagerId()) : null);
    }
}