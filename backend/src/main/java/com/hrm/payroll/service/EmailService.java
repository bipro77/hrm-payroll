package com.hrm.payroll.service;

public interface EmailService {

    /**
     * Send a password-reset link to the given address.
     *
     * @param toEmail  the recipient's email address
     * @param rawToken the opaque UUID token to embed in the reset link
     */
    void sendPasswordResetEmail(String toEmail, String rawToken);

    /**
     * Send a new employee the link to choose their first password.
     *
     * @param toEmail       the recipient's email address (also their username)
     * @param employeeName  used in the greeting
     * @param rawToken      the opaque UUID token to embed in the link
     * @param validForHours how long the link works, shown in the message
     */
    void sendAccountInvitationEmail(String toEmail, String employeeName, String rawToken, long validForHours);
}
