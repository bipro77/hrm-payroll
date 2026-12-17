package com.hrm.payroll.service;

import com.hrm.payroll.dto.MessagingDtos.*;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** End-to-end encrypted messaging. The caller is always named by username; nobody acts for another. */
public interface MessagingService {

    Optional<KeyBundle> findKeys(String username);

    void saveKeys(String username, KeyBundle bundle);

    List<Contact> contacts(String username);

    List<ConversationResponse> conversations(String username);

    ConversationResponse conversation(String username, Long conversationId);

    ConversationResponse create(String username, CreateConversationRequest request);

    ConversationResponse rename(String username, Long conversationId, String name);

    ConversationResponse addMembers(String username, Long conversationId, List<Long> userIds);

    void removeMember(String username, Long conversationId, Long userId);

    ConversationResponse rotateKey(String username, Long conversationId, RotateKeyRequest request);

    List<MessageResponse> messages(String username, Long conversationId, Long before, int limit);

    MessageResponse send(String username, Long conversationId, SendMessageRequest request);

    MessageResponse edit(String username, Long messageId, SendMessageRequest request);

    MessageResponse delete(String username, Long messageId);

    void markRead(String username, Long conversationId, long messageId);

    void typing(String username, Long conversationId);

    AttachmentResponse upload(String username, Long conversationId, byte[] encrypted);

    byte[] download(String username, Long conversationId, UUID attachmentId);
}
