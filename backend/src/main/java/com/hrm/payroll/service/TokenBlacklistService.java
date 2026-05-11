package com.hrm.payroll.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.Instant;

/**
 * Redis-backed JTI blacklist for access tokens.
 *
 * On logout, the token's JTI is stored in Redis with a TTL equal to the
 * token's remaining lifetime — Redis auto-evicts it after expiry.
 *
 * Benefits over in-memory:
 *  - Survives application restarts
 *  - Shared across multiple backend instances (horizontal scaling)
 *  - No manual cleanup needed — Redis TTL handles eviction
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class TokenBlacklistService {

    private static final String PREFIX = "blacklist:jti:";

    private final StringRedisTemplate redisTemplate;

    /**
     * Blacklist a JTI until its natural expiry time.
     * Redis will auto-delete the key after the TTL — no cleanup needed.
     */
    public void blacklist(String jti, Instant tokenExpiry) {
        Duration ttl = Duration.between(Instant.now(), tokenExpiry);
        if (ttl.isNegative() || ttl.isZero()) {
            return; // already expired — no need to blacklist
        }
        redisTemplate.opsForValue().set(PREFIX + jti, "1", ttl);
        log.debug("JTI blacklisted: {} (TTL: {}s)", jti, ttl.getSeconds());
    }

    /**
     * Check if a JTI has been blacklisted (i.e. token was revoked on logout).
     */
    public boolean isBlacklisted(String jti) {
        return Boolean.TRUE.equals(redisTemplate.hasKey(PREFIX + jti));
    }
}
