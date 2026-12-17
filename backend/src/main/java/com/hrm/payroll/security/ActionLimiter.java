package com.hrm.payroll.security;

import com.hrm.payroll.exception.TooManyRequestsException;
import lombok.RequiredArgsConstructor;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import java.time.Duration;

/** Fixed-window caps on actions a signed-in user could otherwise repeat without end. */
@Component
@RequiredArgsConstructor
public class ActionLimiter {

    private final StringRedisTemplate redisTemplate;

    public void check(String action, Long userId, int limit, Duration window) {
        String key = "limit:" + action + ":" + userId;
        Long count = redisTemplate.opsForValue().increment(key);
        if (count != null && count == 1) {
            redisTemplate.expire(key, window);
        }
        if (count == null || count > limit) {
            throw new TooManyRequestsException("Too many requests. Please wait a moment and try again.");
        }
    }
}
