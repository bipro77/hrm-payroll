package com.hrm.payroll.entity;

import jakarta.persistence.*;
import lombok.*;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "call_participants")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class CallParticipant {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    private Long callId;
    private Long userId;
    @Enumerated(EnumType.STRING)
    private com.hrm.payroll.enums.ParticipantStatus status;
    private Instant joinedAt;
    private Instant leftAt;
}
