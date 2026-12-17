package com.hrm.payroll.service;

import com.hrm.payroll.entity.Employee;
import com.hrm.payroll.exception.BadRequestException;
import com.hrm.payroll.repository.EmployeeRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.HashSet;
import java.util.Set;

/**
 * The rules for who may report to whom. Kept in one place because both adding an employee and
 * editing one set a manager, and a wrong answer here would put a loop in the org chart.
 */
@Component
@RequiredArgsConstructor
public class ReportingLine {

    private final EmployeeRepository employees;

    /**
     * Returns the manager to store, after checking the choice.
     *
     * @param employeeId the employee being edited, or null when they are only now being created
     * @param managerId  the chosen manager, never null here
     */
    public Employee resolveManager(Long employeeId, Long managerId) {
        if (managerId.equals(employeeId)) {
            throw new BadRequestException("An employee cannot report to themselves");
        }
        Employee manager = employees.findById(managerId)
                .orElseThrow(() -> new BadRequestException("The chosen manager does not exist"));

        // Walk up from the manager. Reaching the employee means they would end up above themselves.
        // The visited set also stops the walk if bad data already holds a loop.
        Set<Long> visited = new HashSet<>();
        for (Employee above = manager; above != null && visited.add(above.getId()); above = above.getManager()) {
            if (above.getId().equals(employeeId)) {
                throw new BadRequestException(
                        "That would put " + above.getName() + " in their own chain of managers");
            }
        }
        return manager;
    }
}
