package com.hrm.payroll.service.impl;

import com.hrm.payroll.entity.RefreshToken;
import com.hrm.payroll.entity.User;
import com.hrm.payroll.exception.AuthenticationFailedException;
import com.hrm.payroll.repository.RefreshTokenRepository;
import com.hrm.payroll.service.RefreshTokenService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
public class RefreshTokenServiceImpl implements RefreshTokenService {

    private final RefreshTokenRepository refreshTokenRepository;

    @Value("${jwt.refresh-expiration-ms:604800000}")
    private long refreshExpirationMs;

    @Override
    @Transactional
    public RefreshToken create(User user) {
        RefreshToken token = RefreshToken.builder()
                .token(UUID.randomUUID().toString())
                .user(user)
                .familyId(UUID.randomUUID().toString())
                .expiresAt(Instant.now().plusMillis(refreshExpirationMs))
                .revoked(false)
                .build();

        return refreshTokenRepository.save(token);
    }

    @Override
    @Transactional
    public RefreshToken rotate(String rawToken) {
        RefreshToken existing = refreshTokenRepository.findByToken(rawToken)
                .orElseThrow(() -> new AuthenticationFailedException("Invalid refresh token"));

        if (existing.isRevoked()) {
            // Reuse detected: token was already consumed → possible theft → nuke entire family
            log.warn("Refresh token reuse detected for family={}, user={}",
                    existing.getFamilyId(), existing.getUser().getUsername());
            refreshTokenRepository.revokeAllByFamilyId(existing.getFamilyId());
            throw new AuthenticationFailedException("Refresh token reuse detected — please log in again");
        }

        if (existing.getExpiresAt().isBefore(Instant.now())) {
            throw new AuthenticationFailedException("Refresh token has expired");
        }

        // Revoke current token
        existing.setRevoked(true);
        refreshTokenRepository.save(existing);

        // Issue new token in same family (rotation)
        RefreshToken rotated = RefreshToken.builder()
                .token(UUID.randomUUID().toString())
                .user(existing.getUser())
                .familyId(existing.getFamilyId())
                .expiresAt(Instant.now().plusMillis(refreshExpirationMs))
                .revoked(false)
                .build();

        return refreshTokenRepository.save(rotated);
    }

    @Override
    @Transactional
    public void revokeByToken(String rawToken) {
        refreshTokenRepository.findByToken(rawToken).ifPresent(t -> {
            t.setRevoked(true);
            refreshTokenRepository.save(t);
        });
    }

    @Override
    @Transactional
    public void revokeAllForUser(User user) {
        refreshTokenRepository.revokeAllByUser(user);
    }

    /** Remove expired rows to keep the table lean. */
    @Scheduled(fixedRateString = "${jwt.refresh-cleanup-interval-ms:3600000}")
    @Transactional
    public void cleanupExpired() {
        refreshTokenRepository.deleteExpiredBefore(Instant.now());
        log.debug("Expired refresh tokens cleaned up");
    }
}
