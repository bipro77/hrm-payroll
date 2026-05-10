package com.hrm.payroll.service;

import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.concurrent.ConcurrentHashMap;

/**
 * In-memory JTI blacklist for access tokens.
 *
 * On logout or suspicious activity, the token's JTI is stored here until it
 * would have expired naturally — at that point it is evicted.
 *
 * For multi-node deployments, replace with a shared Redis store.
 */
@Slf4j
@Service
public class TokenBlacklistService {

    private final ConcurrentHashMap<String, Instant> blacklist = new ConcurrentHashMap<>();

    public void blacklist(String jti, Instant tokenExpiry) {
        blacklist.put(jti, tokenExpiry);
    }

    public boolean isBlacklisted(String jti) {
        Instant expiry = blacklist.get(jti);
        if (expiry == null) return false;
        if (expiry.isBefore(Instant.now())) {
            blacklist.remove(jti);
            return false;
        }
        return true;
    }

    /** Purge entries whose tokens have already expired — they cannot be used anyway. */
    @Scheduled(fixedRateString = "${jwt.blacklist-cleanup-interval-ms:300000}")
    public void evictExpired() {
        Instant now = Instant.now();
        int removed = 0;
        for (var entry : blacklist.entrySet()) {
            if (entry.getValue().isBefore(now)) {
                blacklist.remove(entry.getKey());
                removed++;
            }
        }
        if (removed > 0) log.debug("Evicted {} expired JTIs from blacklist", removed);
    }
}
