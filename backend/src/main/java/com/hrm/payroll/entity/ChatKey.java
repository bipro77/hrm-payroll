package com.hrm.payroll.entity;

import jakarta.persistence.*;
import lombok.*;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "chat_keys")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ChatKey {
    @Id
    @Column(name = "user_id")
    private Long userId;
    private String publicKey;
    private String wrappedPrivateKey;
    private String salt;
    private String iv;
    private int iterations;
    private Instant updatedAt;
}
