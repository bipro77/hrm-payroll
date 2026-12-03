package com.hrm.payroll.service.impl;

import com.hrm.payroll.service.EmailService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Service;

@Slf4j
@Service
@RequiredArgsConstructor
public class EmailServiceImpl implements EmailService {

    private final JavaMailSender mailSender;

    @Value("${spring.mail.username:}")
    private String fromAddress;

    @Value("${app.frontend-url}")
    private String frontendUrl;

    @Override
    public void sendPasswordResetEmail(String toEmail, String rawToken) {
        String resetLink = frontendUrl + "/reset-password?token=" + rawToken;

        SimpleMailMessage message = new SimpleMailMessage();
        message.setTo(toEmail);
        message.setFrom(fromAddress);
        message.setSubject("Reset Your Password — HRM Payroll");
        message.setText("""
                Hello,

                We received a request to reset your HRM Payroll account password.

                Click the link below to set a new password (expires in 1 hour):

                %s

                If you did not request a password reset, you can safely ignore this email.
                Your password will remain unchanged.

                — HRM Payroll Team
                """.formatted(resetLink));

        try {
            mailSender.send(message);
            log.info("Password reset email sent to: {}", toEmail);
        } catch (Exception ex) {
            log.error("Failed to send password reset email to {}: {}", toEmail, ex.getMessage());
            throw new RuntimeException("Failed to send password reset email", ex);
        }
    }

    @Override
    public void sendAccountInvitationEmail(String toEmail, String employeeName, String rawToken, long validForHours) {
        String link = frontendUrl + "/reset-password?invited=1&token=" + rawToken;

        SimpleMailMessage message = new SimpleMailMessage();
        message.setTo(toEmail);
        message.setFrom(fromAddress);
        message.setSubject("Your HRM Payroll account is ready");
        message.setText("""
                Hello %s,

                An account has been created for you on HRM Payroll.
                Your username is your email address: %s

                Click the link below to choose your password (valid for %d hours):

                %s

                If you were not expecting this, you can ignore this email.

                — HRM Payroll Team
                """.formatted(employeeName, toEmail, validForHours, link));

        try {
            mailSender.send(message);
            log.info("Account invitation email sent to: {}", toEmail);
        } catch (Exception ex) {
            log.error("Failed to send account invitation email to {}: {}", toEmail, ex.getMessage());
            throw new RuntimeException("Failed to send account invitation email", ex);
        }
    }
}
