package com.hrm.payroll.service.impl;

import com.hrm.payroll.dto.ForgotPasswordRequest;
import com.hrm.payroll.dto.ResetPasswordRequest;
import com.hrm.payroll.entity.PasswordResetToken;
import com.hrm.payroll.entity.User;
import com.hrm.payroll.exception.AuthenticationFailedException;
import com.hrm.payroll.repository.PasswordResetTokenRepository;
import com.hrm.payroll.repository.UserRepository;
import com.hrm.payroll.security.DemoAccounts;
import com.hrm.payroll.service.EmailService;
import com.hrm.payroll.service.PasswordResetService;
import com.hrm.payroll.service.RefreshTokenService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
public class PasswordResetServiceImpl implements PasswordResetService {

    private final UserRepository userRepository;
    private final PasswordResetTokenRepository passwordResetTokenRepository;
    private final RefreshTokenService refreshTokenService;
    private final EmailService emailService;
    private final PasswordEncoder passwordEncoder;
    private final DemoAccounts demoAccounts;

    @Value("${auth.password-reset.expiration-ms:3600000}")
    private long expirationMs;

    // ── Public API ───────────────────────────────────────────────────────────

    @Override
    @Transactional
    public void requestPasswordReset(ForgotPasswordRequest request) {
        String email = request.getEmail().trim().toLowerCase();

        User user = userRepository.findByEmail(email).orElse(null);

        if (user == null) {
            // Silently return — never reveal whether the email exists
            log.debug("Password reset requested for unknown email: {}", email);
            return;
        }

        if (demoAccounts.isReadOnly(user.getUsername())) {
            return; // a shared demo password must not be changeable
        }

        // Invalidate any previous unused tokens for this user
        passwordResetTokenRepository.deleteActiveByUser(user);

        PasswordResetToken token = PasswordResetToken.builder()
                .token(UUID.randomUUID().toString())
                .user(user)
                .expiresAt(Instant.now().plusMillis(expirationMs))
                .build();

        passwordResetTokenRepository.save(token);

        // Sending the email inside the transaction means a mail failure rolls back
        // the token insert — no orphaned tokens that block future requests.
        emailService.sendPasswordResetEmail(user.getEmail(), token.getToken());

        log.info("Password reset requested for user: {}", user.getUsername());
    }

    @Override
    @Transactional
    public void resetPassword(ResetPasswordRequest request) {
        PasswordResetToken token = passwordResetTokenRepository
                .findByToken(request.getToken())
                .orElseThrow(() -> new AuthenticationFailedException(
                        "Invalid or expired password reset token"));

        if (token.isUsed()) {
            throw new AuthenticationFailedException(
                    "Password reset token has already been used");
        }

        if (token.getExpiresAt().isBefore(Instant.now())) {
            throw new AuthenticationFailedException(
                    "Password reset token has expired");
        }

        User user = token.getUser();
        user.setPassword(passwordEncoder.encode(request.getNewPassword()));
        user.setPasswordSet(true);
        user.setMustChangePassword(false);
        userRepository.save(user);

        // Mark token consumed — keeps the row for audit; cleanup handles deletion later
        token.setUsed(true);
        passwordResetTokenRepository.save(token);

        // Force re-login on all devices — old refresh tokens are no longer valid
        refreshTokenService.revokeAllForUser(user);

        log.info("Password successfully reset for user: {}", user.getUsername());
    }

    // ── Maintenance ──────────────────────────────────────────────────────────

    /** Remove expired rows to keep the table lean. */
    @Scheduled(fixedRateString = "${auth.password-reset.cleanup-interval-ms:3600000}")
    @Transactional
    public void cleanupExpired() {
        passwordResetTokenRepository.deleteExpiredBefore(Instant.now());
        log.debug("Expired password reset tokens cleaned up");
    }
}
