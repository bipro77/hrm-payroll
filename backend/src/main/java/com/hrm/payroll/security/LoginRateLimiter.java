package com.hrm.payroll.security;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Per-IP brute-force guard for the login endpoint.
 *
 * Allows up to {@code maxAttempts} failures within a sliding window
 * ({@code windowMs}). After that, the IP is locked out for {@code lockoutMs}.
 * On a successful login the counter is reset.
 */
@Slf4j
@Component
public class LoginRateLimiter {

    @Value("${auth.rate-limit.max-attempts:5}")
    private int maxAttempts;

    @Value("${auth.rate-limit.window-ms:60000}")
    private long windowMs;

    @Value("${auth.rate-limit.lockout-ms:900000}")
    private long lockoutMs;

    private record AttemptRecord(int count, Instant windowStart, Instant lockedUntil) {}

    private final ConcurrentHashMap<String, AttemptRecord> records = new ConcurrentHashMap<>();

    public boolean isAllowed(String ip) {
        AttemptRecord rec = records.get(ip);
        if (rec == null) return true;

        if (rec.lockedUntil() != null && Instant.now().isBefore(rec.lockedUntil())) {
            return false;
        }

        // Window expired — treat as fresh
        if (Instant.now().isAfter(rec.windowStart().plusMillis(windowMs))) {
            records.remove(ip);
            return true;
        }

        return rec.count() < maxAttempts;
    }

    public void recordFailure(String ip) {
        records.compute(ip, (key, rec) -> {
            Instant now = Instant.now();

            if (rec == null || now.isAfter(rec.windowStart().plusMillis(windowMs))) {
                return new AttemptRecord(1, now, null);
            }

            int newCount = rec.count() + 1;
            Instant lockUntil = newCount >= maxAttempts
                    ? now.plusMillis(lockoutMs)
                    : rec.lockedUntil();

            if (newCount >= maxAttempts) {
                log.warn("IP {} locked out after {} failed login attempts", ip, newCount);
            }

            return new AttemptRecord(newCount, rec.windowStart(), lockUntil);
        });
    }

    public void recordSuccess(String ip) {
        records.remove(ip);
    }

    /** Clean up stale records every 10 minutes. */
    @Scheduled(fixedRateString = "${auth.rate-limit.cleanup-interval-ms:600000}")
    public void cleanup() {
        Instant cutoff = Instant.now().minusMillis(lockoutMs);
        records.entrySet().removeIf(e -> e.getValue().windowStart().isBefore(cutoff));
    }
}
