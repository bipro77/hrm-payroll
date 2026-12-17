package com.hrm.payroll.dto;

import com.hrm.payroll.enums.ConversationType;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** Request and response bodies of end-to-end encrypted messaging. All key and text fields are Base64. */
public final class MessagingDtos {

    private static final String BASE64 = "[A-Za-z0-9+/]+={0,2}";

    private MessagingDtos() {
    }

    public record KeyBundle(
            @NotNull @Size(max = 256) @Pattern(regexp = BASE64) String publicKey,
            @NotNull @Size(max = 1024) @Pattern(regexp = BASE64) String wrappedPrivateKey,
            @NotNull @Size(max = 64) @Pattern(regexp = BASE64) String salt,
            @NotNull @Size(max = 32) @Pattern(regexp = BASE64) String iv,
            @Min(100_000) @Max(5_000_000) int iterations) {
    }

    public record Contact(Long id, String username, String name, String publicKey) {
    }

    public record Member(Long userId, String username, String name, String publicKey,
                         long lastReadMessageId, boolean active) {
    }

    public record WrappedKey(int keyVersion, Long senderId, String senderPublicKey,
                             String wrappedKey, String iv) {
    }

    public record ConversationResponse(Long id, ConversationType type, String name, Long createdBy,
                                       int keyVersion, boolean needsRekey, long unread,
                                       Instant lastMessageAt, List<Member> members,
                                       List<WrappedKey> keys, MessageResponse lastMessage) {
    }

    public record CreateConversationRequest(
            @NotNull ConversationType type,
            @Size(max = 80) String name,
            @NotEmpty @Size(max = 49) List<@NotNull Long> memberIds) {
    }

    public record AddMembersRequest(@NotEmpty @Size(max = 49) List<@NotNull Long> memberIds) {
    }

    public record RenameRequest(@NotBlank @Size(max = 80) String name) {
    }

    public record MemberKey(
            @NotNull Long userId,
            @NotNull @Size(max = 256) String publicKey,
            @NotNull @Size(max = 128) @Pattern(regexp = BASE64) String wrappedKey,
            @NotNull @Size(max = 32) @Pattern(regexp = BASE64) String iv) {
    }

    public record RotateKeyRequest(@Min(1) int keyVersion, @NotEmpty @Valid List<MemberKey> keys) {
    }

    public record SendMessageRequest(
            @Min(1) int keyVersion,
            @NotNull @Size(max = 32) @Pattern(regexp = BASE64) String iv,
            @NotNull @Size(max = 16000) @Pattern(regexp = BASE64) String ciphertext,
            UUID attachmentId) {
    }

    public record MessageResponse(Long id, Long conversationId, Long senderId, int keyVersion, String iv,
                                  String ciphertext, UUID attachmentId, Instant createdAt,
                                  Instant editedAt, boolean deleted) {
    }

    public record ReadRequest(@Min(1) long messageId) {
    }

    public record AttachmentResponse(UUID id) {
    }
}
