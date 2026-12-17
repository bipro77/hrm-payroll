package com.hrm.payroll.controller;

import com.hrm.payroll.dto.MessagingDtos.*;
import com.hrm.payroll.exception.BadRequestException;
import com.hrm.payroll.service.MessagingService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.io.IOException;
import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/messaging")
@RequiredArgsConstructor
public class MessagingController {

    /** The encrypted file, a little larger than the 5 MB the browser allows before encrypting. */
    static final int MAX_ATTACHMENT_BYTES = 5 * 1024 * 1024 + 64;

    private final MessagingService messaging;

    /** The caller's own key backup, or no content before secure messaging is set up. */
    @GetMapping("/keys/me")
    public ResponseEntity<KeyBundle> getKeys(Authentication auth) {
        return messaging.findKeys(auth.getName())
                .map(ResponseEntity::ok)
                .orElseGet(() -> ResponseEntity.noContent().build());
    }

    @PutMapping("/keys/me")
    public ResponseEntity<Void> saveKeys(@Valid @RequestBody KeyBundle bundle, Authentication auth) {
        messaging.saveKeys(auth.getName(), bundle);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/contacts")
    public List<Contact> contacts(Authentication auth) {
        return messaging.contacts(auth.getName());
    }

    @GetMapping("/conversations")
    public List<ConversationResponse> conversations(Authentication auth) {
        return messaging.conversations(auth.getName());
    }

    @GetMapping("/conversations/{id}")
    public ConversationResponse conversation(@PathVariable Long id, Authentication auth) {
        return messaging.conversation(auth.getName(), id);
    }

    @PostMapping("/conversations")
    public ConversationResponse create(@Valid @RequestBody CreateConversationRequest request, Authentication auth) {
        return messaging.create(auth.getName(), request);
    }

    @PutMapping("/conversations/{id}/name")
    public ConversationResponse rename(@PathVariable Long id, @Valid @RequestBody RenameRequest request,
                                       Authentication auth) {
        return messaging.rename(auth.getName(), id, request.name());
    }

    @PostMapping("/conversations/{id}/members")
    public ConversationResponse addMembers(@PathVariable Long id, @Valid @RequestBody AddMembersRequest request,
                                           Authentication auth) {
        return messaging.addMembers(auth.getName(), id, request.memberIds());
    }

    @DeleteMapping("/conversations/{id}/members/{userId}")
    public ResponseEntity<Void> removeMember(@PathVariable Long id, @PathVariable Long userId, Authentication auth) {
        messaging.removeMember(auth.getName(), id, userId);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/conversations/{id}/keys")
    public ConversationResponse rotateKey(@PathVariable Long id, @Valid @RequestBody RotateKeyRequest request,
                                          Authentication auth) {
        return messaging.rotateKey(auth.getName(), id, request);
    }

    @GetMapping("/conversations/{id}/messages")
    public List<MessageResponse> messages(@PathVariable Long id,
                                          @RequestParam(required = false) Long before,
                                          @RequestParam(defaultValue = "30") int limit,
                                          Authentication auth) {
        return messaging.messages(auth.getName(), id, before, limit);
    }

    @PostMapping("/conversations/{id}/messages")
    public MessageResponse send(@PathVariable Long id, @Valid @RequestBody SendMessageRequest request,
                                Authentication auth) {
        return messaging.send(auth.getName(), id, request);
    }

    @PutMapping("/messages/{messageId}")
    public MessageResponse edit(@PathVariable Long messageId, @Valid @RequestBody SendMessageRequest request,
                                Authentication auth) {
        return messaging.edit(auth.getName(), messageId, request);
    }

    @DeleteMapping("/messages/{messageId}")
    public MessageResponse delete(@PathVariable Long messageId, Authentication auth) {
        return messaging.delete(auth.getName(), messageId);
    }

    @PutMapping("/conversations/{id}/read")
    public ResponseEntity<Void> markRead(@PathVariable Long id, @Valid @RequestBody ReadRequest request,
                                         Authentication auth) {
        messaging.markRead(auth.getName(), id, request.messageId());
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/conversations/{id}/typing")
    public ResponseEntity<Void> typing(@PathVariable Long id, Authentication auth) {
        messaging.typing(auth.getName(), id);
        return ResponseEntity.noContent().build();
    }

    /** The body is the already-encrypted file. Its name and type travel inside the encrypted message. */
    @PostMapping(path = "/conversations/{id}/attachments", consumes = MediaType.APPLICATION_OCTET_STREAM_VALUE)
    public AttachmentResponse upload(@PathVariable Long id, HttpServletRequest request, Authentication auth)
            throws IOException {
        byte[] data = request.getInputStream().readNBytes(MAX_ATTACHMENT_BYTES + 1);
        if (data.length > MAX_ATTACHMENT_BYTES) {
            throw new BadRequestException("The file is larger than 5 MB");
        }
        return messaging.upload(auth.getName(), id, data);
    }

    @GetMapping("/conversations/{id}/attachments/{attachmentId}")
    public ResponseEntity<byte[]> download(@PathVariable Long id, @PathVariable UUID attachmentId,
                                           Authentication auth) {
        return ResponseEntity.ok()
                .contentType(MediaType.APPLICATION_OCTET_STREAM)
                .body(messaging.download(auth.getName(), id, attachmentId));
    }
}
