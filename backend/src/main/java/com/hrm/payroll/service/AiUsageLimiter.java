package com.hrm.payroll.service;

import com.hrm.payroll.config.AiProperties;
import lombok.RequiredArgsConstructor;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.Duration;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

/** Caps calls to the model, per caller and hour and for everyone per day, across all AI features. */
@Component
@RequiredArgsConstructor
public class AiUsageLimiter {

    private static final DateTimeFormatter HOUR = DateTimeFormatter.ofPattern("yyyyMMddHH");

    private final StringRedisTemplate redisTemplate;
    private final AiProperties properties;

    /** Counts one call and says whether it may go ahead. */
    public boolean tryAcquire(String username) {
        LocalDateTime now = LocalDateTime.now(Clock.systemUTC());
        return count("ai:limit:user:" + username + ":" + HOUR.format(now), Duration.ofHours(1))
                        <= properties.userHourlyLimit()
                && count("ai:limit:day:" + now.toLocalDate(), Duration.ofDays(1)) <= properties.dailyLimit();
    }

    private long count(String key, Duration ttl) {
        Long value = redisTemplate.opsForValue().increment(key);
        if (value != null && value == 1) {
            redisTemplate.expire(key, ttl);
        }
        return value == null ? Long.MAX_VALUE : value;
    }
}
