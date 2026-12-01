package com.hrm.payroll.entity;

import com.hrm.payroll.enums.AuditAction;
import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.Instant;

/**
 * One immutable entry in the audit trail.
 *
 * Design:
 * - No setters and no update or delete path: entries are written once.
 * - The actor is stored as text, not a foreign key, so the trail survives
 *   deletion of the user or the record it refers to.
 * - Never store passwords, tokens or other secrets in {@code details}.
 */
@Entity
@Getter
@Builder
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@AllArgsConstructor(access = AccessLevel.PRIVATE)
@Table(
        name = "audit_logs",
        indexes = {
                @Index(name = "idx_audit_occurred_at", columnList = "occurred_at"),
                @Index(name = "idx_audit_actor",       columnList = "actor"),
                @Index(name = "idx_audit_action",      columnList = "action")
        }
)
public class AuditLog {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "occurred_at", nullable = false, updatable = false)
    private Instant occurredAt;

    /** Username of whoever performed the action, or "system" / "anonymous". */
    @Column(nullable = false, updatable = false, length = 100)
    private String actor;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, updatable = false, length = 40)
    private AuditAction action;

    /** Kind of record affected, for example "USER" or "PAYROLL". */
    @Column(name = "target_type", updatable = false, length = 40)
    private String targetType;

    @Column(name = "target_id", updatable = false, length = 64)
    private String targetId;

    @Column(updatable = false, length = 500)
    private String details;
}
