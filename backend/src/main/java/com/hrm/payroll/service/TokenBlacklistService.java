package com.hrm.payroll.service;

import java.time.Instant;

/**
 * Contract for blacklisting JWT access tokens on logout.
 *
 * Implementations store the token's JTI until its natural expiry so that
 * revoked tokens are rejected by the auth filter even before they expire.
 */
public interface TokenBlacklistService {

    /**
     * Blacklist a JTI until its natural expiry time.
     *
     * @param jti         the unique JWT ID claim to revoke
     * @param tokenExpiry the token's expiry instant — used to set the TTL
     */
    void blacklist(String jti, Instant tokenExpiry);

    /**
     * Check whether a JTI has been blacklisted (i.e. revoked on logout).
     *
     * @param jti the JWT ID claim to check
     * @return true if the token has been revoked
     */
    boolean isBlacklisted(String jti);
}
