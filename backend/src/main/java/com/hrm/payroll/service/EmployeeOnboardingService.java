package com.hrm.payroll.service;

import com.hrm.payroll.dto.OnboardEmployeeRequest;
import com.hrm.payroll.dto.OnboardEmployeeResponse;
import com.hrm.payroll.entity.Role;

public interface EmployeeOnboardingService {

    /** Creates the employee and, if requested, a login account and its invitation email. */
    OnboardEmployeeResponse onboard(OnboardEmployeeRequest request);

    /**
     * Creates a login account for an employee who has none, using the employee's email as the
     * username, and sends the invitation. For employees added before onboarding existed.
     */
    OnboardEmployeeResponse createAccount(Long employeeId, Role role);

    /** Issues a fresh invitation link to an employee whose account has no password yet. */
    void resendInvitation(Long employeeId);
}
