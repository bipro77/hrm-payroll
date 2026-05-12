package com.hrm.payroll.service.impl;

import com.hrm.payroll.service.TokenBlacklistService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.Instant;

/**
 * Redis-backed implementation of {@link TokenBlacklistService}.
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
public class TokenBlacklistServiceImpl implements TokenBlacklistService {

    private static final String PREFIX = "blacklist:jti:";

    private final StringRedisTemplate redisTemplate;

    @Override
    public void blacklist(String jti, Instant tokenExpiry) {
        Duration ttl = Duration.between(Instant.now(), tokenExpiry);
        if (ttl.isNegative() || ttl.isZero()) {
            return; // already expired — no need to blacklist
        }
        redisTemplate.opsForValue().set(PREFIX + jti, "1", ttl);
        log.debug("JTI blacklisted: {} (TTL: {}s)", jti, ttl.getSeconds());
    }

    @Override
    public boolean isBlacklisted(String jti) {
        return Boolean.TRUE.equals(redisTemplate.hasKey(PREFIX + jti));
    }
}
