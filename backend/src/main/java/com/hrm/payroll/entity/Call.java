package com.hrm.payroll.entity;

import jakarta.persistence.*;
import lombok.*;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "calls")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Call {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    private Long conversationId;
    private Long startedBy;
    private boolean video;
    @Enumerated(EnumType.STRING)
    private com.hrm.payroll.enums.CallStatus status;
    private int keyVersion;
    private Instant createdAt;
    private Instant answeredAt;
    private Instant endedAt;
}
