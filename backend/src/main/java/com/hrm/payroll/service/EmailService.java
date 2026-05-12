package com.hrm.payroll.service;

public interface EmailService {

    /**
     * Send a password-reset link to the given address.
     *
     * @param toEmail  the recipient's email address
     * @param rawToken the opaque UUID token to embed in the reset link
     */
    void sendPasswordResetEmail(String toEmail, String rawToken);
}
