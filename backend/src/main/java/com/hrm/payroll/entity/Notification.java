package com.hrm.payroll.entity;

import com.hrm.payroll.enums.NotificationType;
import jakarta.persistence.*;
import lombok.*;

import java.time.Instant;

/** One message in a user's notification list. Visible to its owner only. */
@Entity
@Table(name = "notifications")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Notification {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "user_id", nullable = false)
    private Long userId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private NotificationType type;

    @Column(nullable = false, length = 120)
    private String title;

    @Column(nullable = false, length = 255)
    private String body;

    /** Page inside the app to open when the notification is clicked. */
    @Column(length = 120)
    private String link;

    @Column(name = "read_at")
    private Instant readAt;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;
}
