package com.hrm.payroll.entity;

import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import java.time.LocalDateTime;

/**
 * Represents an authenticated system user.
 *
 * Responsibilities:
 * - Stores credentials and role for authorization
 * - Owns association with Employee profile (optional)
 *
 * Design:
 * - One-to-one ownership with Employee (FK in users table)
 * - Supports role-based access control (RBAC)
 */
@Entity
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
@Table(
        name = "users",
        indexes = {
                @Index(name = "idx_user_username",   columnList = "username"),
                @Index(name = "idx_user_email",      columnList = "email"),
                @Index(name = "idx_user_employee_id", columnList = "employee_id")
        }
)
public class User {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /**
     * Unique identifier for authentication.
     * Indexed for fast lookup during login.
     */
    @Column(nullable = false, unique = true, length = 120)
    private String username;

    /**
     * Hashed password (BCrypt or stronger).
     * Excluded from API responses for security.
     */
    @JsonIgnore
    @Column(nullable = false)
    private String password;

    /**
     * False while an account created by HR is waiting for its owner to choose a password
     * through the invitation link. Until then the stored hash is random and cannot be used.
     */
    @Builder.Default
    @Column(name = "password_set", nullable = false)
    private boolean passwordSet = true;

    /**
     * True while the password is one HR chose for the employee. Everything except changing the
     * password and signing out is refused until the owner has replaced it.
     */
    @Builder.Default
    @Column(name = "must_change_password", nullable = false)
    private boolean mustChangePassword = false;

    @Column(nullable = false, unique = true, length = 120)
    private String email;

    /**
     * Role used for authorization (for example, ROLE_ADMIN).
     * Stored as string to ensure stability across enum changes.
     */
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private Role role;

    /**
     * Optional link to Employee profile.
     * - Owner side of the relationship (FK: employee_id)
     * - Enforces one-to-one mapping via unique constraint
     * - Lazy loading to avoid unnecessary joins
     */
    @OneToOne(fetch = FetchType.LAZY, optional = true)
    @JoinColumn(name = "employee_id", unique = true)
    private Employee employee;

    /**
     * Single flag controlling both authentication eligibility and business-level
     * access. Set to false to soft-deactivate a user without deleting them.
     * Mapped to Spring Security's enabled flag in CustomUserDetailsService.
     */
    @Builder.Default
    @Column(nullable = false)
    private boolean active = true;

    @CreationTimestamp
    private LocalDateTime createdAt;

    @UpdateTimestamp
    private LocalDateTime updatedAt;
}
