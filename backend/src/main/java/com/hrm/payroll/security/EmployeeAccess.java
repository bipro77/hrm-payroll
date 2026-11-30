package com.hrm.payroll.security;

import com.hrm.payroll.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Component;

/**
 * Record-level access checks for employee data, referenced from
 * {@code @PreAuthorize} expressions as {@code @employeeAccess}.
 */
@Component("employeeAccess")
@RequiredArgsConstructor
public class EmployeeAccess {

    private final UserRepository userRepository;

    /** True when the authenticated user's linked employee record has this id. */
    public boolean isOwnRecord(Long employeeId, Authentication authentication) {
        if (employeeId == null || authentication == null || !authentication.isAuthenticated()) {
            return false;
        }
        return userRepository.findEmployeeIdByUsername(authentication.getName())
                .map(employeeId::equals)
                .orElse(false);
    }
}
