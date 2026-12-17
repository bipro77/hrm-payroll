package com.hrm.payroll.entity;

import jakarta.persistence.*;
import lombok.*;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "messages")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Message {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    private Long conversationId;
    private Long senderId;
    private int keyVersion;
    private String iv;
    @Column(length = 16000)
    private String ciphertext;
    private UUID attachmentId;
    private Instant createdAt;
    private Instant editedAt;
    private Instant deletedAt;
}
