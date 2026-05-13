package com.hrm.payroll.repository;

import com.hrm.payroll.entity.PasswordResetToken;
import com.hrm.payroll.entity.User;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.Optional;

@Repository
public interface PasswordResetTokenRepository extends JpaRepository<PasswordResetToken, Long> {

    Optional<PasswordResetToken> findByToken(String token);

    /** Remove expired rows — called by the scheduled cleanup task. */
    @Modifying
    @Query("DELETE FROM PasswordResetToken p WHERE p.expiresAt < :cutoff")
    void deleteExpiredBefore(@Param("cutoff") Instant cutoff);

    /**
     * Invalidate any existing unused tokens for this user before issuing a new one.
     * Prevents a user from accumulating multiple valid reset tokens via spamming the endpoint.
     */
    @Modifying
    @Query("DELETE FROM PasswordResetToken p WHERE p.user = :user AND p.used = false")
    void deleteActiveByUser(@Param("user") User user);
}
