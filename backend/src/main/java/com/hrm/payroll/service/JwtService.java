package com.hrm.payroll.service;

import java.time.Instant;

public interface JwtService {

    /** Generate a signed access token embedding a unique JTI claim. */
    String generateToken(String username, String role);

    long getExpirationSeconds();

    String extractUsername(String token);

    String extractRole(String token);

    /** Extract the JTI (JWT ID) claim — used for blacklisting on logout. */
    String extractJti(String token);

    /** Return the token's expiry as an Instant — needed to set blacklist TTL. */
    Instant extractExpiry(String token);

    boolean validateToken(String token, String username);
}
