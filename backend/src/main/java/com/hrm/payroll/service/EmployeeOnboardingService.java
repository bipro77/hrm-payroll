package com.hrm.payroll.service;

import com.hrm.payroll.dto.OnboardEmployeeRequest;
import com.hrm.payroll.dto.OnboardEmployeeResponse;
import com.hrm.payroll.entity.Role;

public interface EmployeeOnboardingService {

    /** Creates the employee and, if requested, a login account with a temporary password. */
    OnboardEmployeeResponse onboard(OnboardEmployeeRequest request);

    /**
     * Creates a login account for an employee who has none, using the employee's email as the
     * username and the given temporary password. For employees added before onboarding existed.
     */
    OnboardEmployeeResponse createAccount(Long employeeId, Role role, String temporaryPassword);

    /** Issues a fresh invitation link to an employee whose account has no password yet. */
    void resendInvitation(Long employeeId);
}
