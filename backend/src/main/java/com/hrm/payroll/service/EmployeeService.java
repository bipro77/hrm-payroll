package com.hrm.payroll.service;

import com.hrm.payroll.dto.EmployeeDto;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

public interface EmployeeService {

    EmployeeDto createEmployee(EmployeeDto dto);

    /** All employees, or those matching the search text when one is given. */
    Page<EmployeeDto> getAllEmployees(String search, Pageable pageable);

    EmployeeDto getEmployeeById(Long id);

    EmployeeDto updateEmployee(Long id, EmployeeDto dto);

    void deleteEmployee(Long id);
}