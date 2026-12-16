package com.hrm.payroll.security;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import java.util.concurrent.TimeUnit;

/**
 * Per-IP brute-force guard for the login endpoint, backed by Redis.
 *
 * Redis provides two keys per IP:
 *   rate:login:attempts:{ip}  — failure counter, TTL = windowMs (auto-evicted)
 *   rate:login:lockout:{ip}   — lockout sentinel, TTL = lockoutMs (auto-evicted)
 *
 * Because Redis manages TTL, no periodic cleanup job is needed and the state
 * survives application restarts and is shared across multiple backend instances.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class LoginRateLimiter {

    private static final String ATTEMPTS_PREFIX = "rate:login:attempts:";
    private static final String LOCKOUT_PREFIX  = "rate:login:lockout:";

    @Value("${auth.rate-limit.max-attempts:5}")
    private int maxAttempts;

    @Value("${auth.rate-limit.window-ms:60000}")
    private long windowMs;

    @Value("${auth.rate-limit.lockout-ms:300000}")
    private long lockoutMs;

    private final StringRedisTemplate redisTemplate;

    public boolean isAllowed(String ip) {
        if (Boolean.TRUE.equals(redisTemplate.hasKey(LOCKOUT_PREFIX + ip))) {
            return false;
        }
        String raw = redisTemplate.opsForValue().get(ATTEMPTS_PREFIX + ip);
        return raw == null || Integer.parseInt(raw) < maxAttempts;
    }

    /** Seconds left on this IP's lockout, or 0 when it is not locked out. */
    public long lockoutSecondsRemaining(String ip) {
        Long seconds = redisTemplate.getExpire(LOCKOUT_PREFIX + ip, TimeUnit.SECONDS);
        return seconds == null || seconds < 0 ? 0 : seconds;
    }

    public void recordFailure(String ip) {
        String key = ATTEMPTS_PREFIX + ip;
        Long count = redisTemplate.opsForValue().increment(key);

        if (count != null && count == 1) {
            // First failure in this window — set the window TTL
            redisTemplate.expire(key, windowMs, TimeUnit.MILLISECONDS);
        }

        if (count != null && count >= maxAttempts) {
            redisTemplate.opsForValue().set(LOCKOUT_PREFIX + ip, "1", lockoutMs, TimeUnit.MILLISECONDS);
            log.warn("IP {} locked out after {} failed login attempts", ip, count);
        }
    }

    public void recordSuccess(String ip) {
        redisTemplate.delete(ATTEMPTS_PREFIX + ip);
        redisTemplate.delete(LOCKOUT_PREFIX + ip);
    }
}
