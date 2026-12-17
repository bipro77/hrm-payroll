package com.hrm.payroll.entity;

import jakarta.persistence.*;
import lombok.*;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "conversations")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Conversation {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Enumerated(EnumType.STRING)
    private com.hrm.payroll.enums.ConversationType type;
    private String name;
    private String directKey;
    private Long createdBy;
    private int keyVersion;
    private Instant createdAt;
    private Instant lastMessageAt;
}
