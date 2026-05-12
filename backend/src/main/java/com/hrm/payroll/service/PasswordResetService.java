package com.hrm.payroll.service;

import com.hrm.payroll.dto.ForgotPasswordRequest;
import com.hrm.payroll.dto.ResetPasswordRequest;

public interface PasswordResetService {

    /**
     * Generate a one-time reset token and email the link to the user.
     * Always returns silently even when the email is not found (prevents enumeration).
     */
    void requestPasswordReset(ForgotPasswordRequest request);

    /**
     * Validate the token, update the password, and revoke all active sessions.
     *
     * @throws com.hrm.payroll.exception.AuthenticationFailedException for invalid/expired/used tokens
     */
    void resetPassword(ResetPasswordRequest request);
}
