package com.hrm.payroll.service;

import com.hrm.payroll.entity.RefreshToken;
import com.hrm.payroll.entity.User;

public interface RefreshTokenService {

    /** Create a new refresh token for the given user (starts a new token family). */
    RefreshToken create(User user);

    /**
     * Validate and rotate: revokes the presented token, returns a new one.
     * Throws AuthenticationFailedException if the token is invalid, expired, or revoked (reuse).
     */
    RefreshToken rotate(String rawToken);

    /** Revoke a specific token by its raw value (used on logout). */
    void revokeByToken(String rawToken);

    /** Revoke all tokens for a user (used on password change / force-logout-all). */
    void revokeAllForUser(User user);
}
