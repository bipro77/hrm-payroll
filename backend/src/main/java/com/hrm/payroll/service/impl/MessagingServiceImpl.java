package com.hrm.payroll.service.impl;

import com.hrm.payroll.dto.MessagingDtos.*;
import com.hrm.payroll.entity.*;
import com.hrm.payroll.enums.ConversationType;
import com.hrm.payroll.exception.BadRequestException;
import com.hrm.payroll.exception.DuplicateResourceException;
import com.hrm.payroll.exception.ResourceNotFoundException;
import com.hrm.payroll.realtime.RealtimeHub;
import com.hrm.payroll.repository.*;
import com.hrm.payroll.security.ActionLimiter;
import com.hrm.payroll.service.CallService;
import com.hrm.payroll.service.ChatDirectory;
import com.hrm.payroll.service.MessagingService;
import com.hrm.payroll.service.PushService;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Limit;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
@Transactional
@RequiredArgsConstructor
public class MessagingServiceImpl implements MessagingService {

    public static final int MAX_MEMBERS = 50;

    private final ChatKeyRepository chatKeys;
    private final ConversationRepository conversations;
    private final ConversationMemberRepository members;
    private final ConversationKeyRepository conversationKeys;
    private final MessageRepository messages;
    private final AttachmentRepository attachments;
    private final UserRepository users;
    private final ChatDirectory directory;
    private final ActionLimiter limiter;
    private final RealtimeHub hub;
    private final PushService push;
    private final CallService calls;

    // ── Keys and people ──────────────────────────────────────────────────────

    @Override
    @Transactional(readOnly = true)
    public Optional<KeyBundle> findKeys(String username) {
        return chatKeys.findById(directory.require(username).getId())
                .map(k -> new KeyBundle(k.getPublicKey(), k.getWrappedPrivateKey(), k.getSalt(),
                        k.getIv(), k.getIterations()));
    }

    @Override
    public void saveKeys(String username, KeyBundle bundle) {
        User me = directory.require(username);
        limiter.check("chat-keys", me.getId(), 10, Duration.ofHours(1));
        chatKeys.save(ChatKey.builder()
                .userId(me.getId())
                .publicKey(bundle.publicKey())
                .wrappedPrivateKey(bundle.wrappedPrivateKey())
                .salt(bundle.salt())
                .iv(bundle.iv())
                .iterations(bundle.iterations())
                .updatedAt(Instant.now())
                .build());
        // Everyone who talks to this person must wrap a new conversation key for the new public key.
        for (Conversation conversation : conversations.findForUser(me.getId())) {
            notifyChanged(conversation.getId(), activeUserIds(conversation.getId()));
        }
    }

    @Override
    @Transactional(readOnly = true)
    public List<Contact> contacts(String username) {
        User me = directory.require(username);
        Map<Long, String> publicKeys = chatKeys.findAll().stream()
                .collect(Collectors.toMap(ChatKey::getUserId, ChatKey::getPublicKey));
        return users.findAll().stream()
                .filter(user -> !user.getId().equals(me.getId()) && directory.isReachable(user))
                .map(user -> new Contact(user.getId(), user.getUsername(), ChatDirectory.displayName(user),
                        publicKeys.get(user.getId())))
                .sorted(Comparator.comparing(Contact::name, String.CASE_INSENSITIVE_ORDER))
                .toList();
    }

    // ── Conversations ────────────────────────────────────────────────────────

    @Override
    @Transactional(readOnly = true)
    public List<ConversationResponse> conversations(String username) {
        User me = directory.require(username);
        Map<Long, Long> unread = unreadCounts(me.getId());
        return conversations.findForUser(me.getId()).stream()
                .map(c -> toResponse(c, me.getId(), unread.getOrDefault(c.getId(), 0L)))
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public ConversationResponse conversation(String username, Long conversationId) {
        User me = directory.require(username);
        requireMember(conversationId, me.getId());
        return toResponse(require(conversationId), me.getId(),
                unreadCounts(me.getId()).getOrDefault(conversationId, 0L));
    }

    @Override
    public ConversationResponse create(String username, CreateConversationRequest request) {
        User me = directory.require(username);
        limiter.check("conversation", me.getId(), 30, Duration.ofHours(1));
        Set<Long> others = new LinkedHashSet<>(request.memberIds());
        others.remove(me.getId());

        boolean direct = request.type() == ConversationType.DIRECT;
        if (direct && others.size() != 1) {
            throw new BadRequestException("A direct conversation needs exactly one other person");
        }
        if (!direct && (others.isEmpty() || request.name() == null || request.name().isBlank())) {
            throw new BadRequestException("A group needs a name and at least one other person");
        }
        requireContactable(others);

        String directKey = null;
        if (direct) {
            long other = others.iterator().next();
            directKey = Math.min(me.getId(), other) + ":" + Math.max(me.getId(), other);
            Optional<Conversation> existing = conversations.findByDirectKey(directKey);
            if (existing.isPresent()) {
                return toResponse(existing.get(), me.getId(), 0);
            }
        }

        Instant now = Instant.now();
        Conversation conversation = conversations.save(Conversation.builder()
                .type(request.type())
                .name(direct ? null : request.name().trim())
                .directKey(directKey)
                .createdBy(me.getId())
                .createdAt(now)
                .lastMessageAt(now)
                .build());
        others.add(me.getId());
        others.forEach(userId -> members.save(ConversationMember.builder()
                .conversationId(conversation.getId()).userId(userId).joinedAt(now).build()));
        notifyChanged(conversation.getId(), others);
        return toResponse(conversation, me.getId(), 0);
    }

    @Override
    public ConversationResponse rename(String username, Long conversationId, String name) {
        User me = directory.require(username);
        Conversation conversation = requireGroupOwnedBy(conversationId, me);
        conversation.setName(name.trim());
        notifyChanged(conversationId, activeUserIds(conversationId));
        return toResponse(conversation, me.getId(), 0);
    }

    @Override
    public ConversationResponse addMembers(String username, Long conversationId, List<Long> userIds) {
        User me = directory.require(username);
        Conversation conversation = requireGroupOwnedBy(conversationId, me);
        Set<Long> adding = new LinkedHashSet<>(userIds);
        adding.removeAll(activeUserIds(conversationId));
        requireContactable(adding);
        if (activeUserIds(conversationId).size() + adding.size() > MAX_MEMBERS) {
            throw new BadRequestException("A group can have at most " + MAX_MEMBERS + " people");
        }
        Instant now = Instant.now();
        adding.forEach(userId -> {
            ConversationMember member = members.findByConversationIdAndUserId(conversationId, userId)
                    .orElseGet(() -> ConversationMember.builder()
                            .conversationId(conversationId).userId(userId).build());
            member.setJoinedAt(now);
            member.setLeftAt(null);
            members.save(member);
        });
        notifyChanged(conversationId, activeUserIds(conversationId));
        return toResponse(conversation, me.getId(), 0);
    }

    /** The group's creator can remove anyone; anyone can leave. */
    @Override
    public void removeMember(String username, Long conversationId, Long userId) {
        User me = directory.require(username);
        requireMember(conversationId, me.getId());
        Conversation conversation = require(conversationId);
        if (conversation.getType() != ConversationType.GROUP) {
            throw new BadRequestException("Only groups have members to remove");
        }
        if (!userId.equals(me.getId()) && !conversation.getCreatedBy().equals(me.getId())) {
            throw new AccessDeniedException("Only the person who created the group can remove others");
        }
        ConversationMember member = requireMember(conversationId, userId);
        Set<Long> before = activeUserIds(conversationId);
        member.setLeftAt(Instant.now());
        members.saveAndFlush(member);
        // A group is never left without someone who can manage it.
        if (conversation.getCreatedBy().equals(userId)) {
            activeUserIds(conversationId).stream().findFirst().ifPresent(conversation::setCreatedBy);
        }
        calls.removeFromLiveCall(conversationId, userId);
        notifyChanged(conversationId, before);
    }

    /**
     * Stores a new conversation key, wrapped by the caller's browser once for every member. It must
     * cover exactly the current members and their current public keys.
     */
    @Override
    public ConversationResponse rotateKey(String username, Long conversationId, RotateKeyRequest request) {
        User me = directory.require(username);
        requireMember(conversationId, me.getId());
        Conversation conversation = conversations.lockById(conversationId).orElseThrow();
        if (request.keyVersion() != conversation.getKeyVersion() + 1) {
            throw new DuplicateResourceException("The conversation key was changed by someone else");
        }
        Set<Long> expected = activeUserIds(conversationId);
        Map<Long, String> current = publicKeys(expected);
        ChatKey mine = chatKeys.findById(me.getId())
                .orElseThrow(() -> new BadRequestException("Set up secure messaging first"));

        Set<Long> covered = request.keys().stream().map(MemberKey::userId).collect(Collectors.toSet());
        boolean complete = covered.equals(expected) && request.keys().size() == expected.size()
                && request.keys().stream().allMatch(k -> k.publicKey().equals(current.get(k.userId())));
        if (!complete) {
            throw new DuplicateResourceException("The members or their keys changed. Please try again.");
        }
        request.keys().forEach(k -> conversationKeys.save(ConversationKey.builder()
                .conversationId(conversationId)
                .userId(k.userId())
                .keyVersion(request.keyVersion())
                .senderId(me.getId())
                .senderPublicKey(mine.getPublicKey())
                .recipientPublicKey(k.publicKey())
                .wrappedKey(k.wrappedKey())
                .iv(k.iv())
                .build()));
        conversation.setKeyVersion(request.keyVersion());
        notifyChanged(conversationId, expected);
        return toResponse(conversation, me.getId(), 0);
    }

    // ── Messages ─────────────────────────────────────────────────────────────

    /** Newest first. People added to a group later do not see what was said before. */
    @Override
    @Transactional(readOnly = true)
    public List<MessageResponse> messages(String username, Long conversationId, Long before, int limit) {
        User me = directory.require(username);
        ConversationMember member = requireMember(conversationId, me.getId());
        return messages.findByConversationIdAndIdLessThanOrderByIdDesc(conversationId,
                        before == null ? Long.MAX_VALUE : before, Limit.of(Math.clamp(limit, 1, 100)))
                .stream()
                .filter(m -> !m.getCreatedAt().isBefore(member.getJoinedAt()))
                .map(MessagingServiceImpl::toResponse)
                .toList();
    }

    @Override
    public MessageResponse send(String username, Long conversationId, SendMessageRequest request) {
        User me = directory.require(username);
        requireMember(conversationId, me.getId());
        limiter.check("message", me.getId(), 60, Duration.ofMinutes(1));
        Conversation conversation = require(conversationId);
        requireCurrentKey(conversation, request.keyVersion());
        if (request.attachmentId() != null) {
            Attachment attachment = attachments.findById(request.attachmentId())
                    .filter(a -> a.getConversationId().equals(conversationId)
                            && a.getUploaderId().equals(me.getId()))
                    .orElseThrow(() -> new BadRequestException("Unknown attachment"));
            if (messages.existsByAttachmentId(attachment.getId())) {
                throw new BadRequestException("The attachment was already sent");
            }
        }
        Message message = messages.save(Message.builder()
                .conversationId(conversationId)
                .senderId(me.getId())
                .keyVersion(request.keyVersion())
                .iv(request.iv())
                .ciphertext(request.ciphertext())
                .attachmentId(request.attachmentId())
                .createdAt(Instant.now())
                .build());
        conversation.setLastMessageAt(message.getCreatedAt());

        Set<Long> recipients = activeUserIds(conversationId);
        hub.publish(recipients, "message", Map.of("conversationId", conversationId,
                "messageId", message.getId(), "senderId", me.getId()));
        Set<Long> offline = recipients.stream()
                .filter(id -> !id.equals(me.getId()) && !hub.isConnected(id))
                .collect(Collectors.toSet());
        push.notify(offline, "message", "PayCore", "New message from " + ChatDirectory.displayName(me));
        return toResponse(message);
    }

    @Override
    public MessageResponse edit(String username, Long messageId, SendMessageRequest request) {
        User me = directory.require(username);
        Message message = requireOwnMessage(messageId, me.getId());
        requireCurrentKey(require(message.getConversationId()), request.keyVersion());
        message.setKeyVersion(request.keyVersion());
        message.setIv(request.iv());
        message.setCiphertext(request.ciphertext());
        message.setEditedAt(Instant.now());
        notifyMessageChanged(message);
        return toResponse(message);
    }

    /** Removes the content for everyone and leaves a "message deleted" marker. */
    @Override
    public MessageResponse delete(String username, Long messageId) {
        User me = directory.require(username);
        Message message = requireOwnMessage(messageId, me.getId());
        UUID attachmentId = message.getAttachmentId();
        message.setIv(null);
        message.setCiphertext(null);
        message.setAttachmentId(null);
        message.setDeletedAt(Instant.now());
        if (attachmentId != null) {
            messages.flush();
            attachments.deleteById(attachmentId);
        }
        notifyMessageChanged(message);
        return toResponse(message);
    }

    @Override
    public void markRead(String username, Long conversationId, long messageId) {
        User me = directory.require(username);
        ConversationMember member = requireMember(conversationId, me.getId());
        long newest = messages.findFirstByConversationIdOrderByIdDesc(conversationId)
                .map(Message::getId).orElse(0L);
        long upTo = Math.min(messageId, newest);
        if (upTo > member.getLastReadMessageId()) {
            member.setLastReadMessageId(upTo);
            hub.publish(activeUserIds(conversationId), "read",
                    Map.of("conversationId", conversationId, "userId", me.getId(), "messageId", upTo));
        }
    }

    @Override
    @Transactional(readOnly = true)
    public void typing(String username, Long conversationId) {
        User me = directory.require(username);
        requireMember(conversationId, me.getId());
        limiter.check("typing", me.getId(), 60, Duration.ofMinutes(1));
        Set<Long> others = activeUserIds(conversationId);
        others.remove(me.getId());
        hub.publish(others, "typing", Map.of("conversationId", conversationId, "userId", me.getId()));
    }

    @Override
    public AttachmentResponse upload(String username, Long conversationId, byte[] encrypted) {
        User me = directory.require(username);
        requireMember(conversationId, me.getId());
        limiter.check("attachment", me.getId(), 30, Duration.ofHours(1));
        if (encrypted.length == 0) {
            throw new BadRequestException("The file is empty");
        }
        Attachment attachment = attachments.save(Attachment.builder()
                .id(UUID.randomUUID())
                .conversationId(conversationId)
                .uploaderId(me.getId())
                .data(encrypted)
                .createdAt(Instant.now())
                .build());
        return new AttachmentResponse(attachment.getId());
    }

    @Override
    @Transactional(readOnly = true)
    public byte[] download(String username, Long conversationId, UUID attachmentId) {
        User me = directory.require(username);
        requireMember(conversationId, me.getId());
        return attachments.findById(attachmentId)
                .filter(a -> a.getConversationId().equals(conversationId))
                .orElseThrow(() -> new ResourceNotFoundException("Attachment", "id", attachmentId))
                .getData();
    }

    // ── Helpers ──────────────────────────────────────────────────────────────

    private Conversation require(Long id) {
        return conversations.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Conversation", "id", id));
    }

    /** Not found, rather than forbidden: outsiders learn nothing about which conversations exist. */
    private ConversationMember requireMember(Long conversationId, Long userId) {
        return members.findByConversationIdAndUserId(conversationId, userId)
                .filter(m -> m.getLeftAt() == null)
                .orElseThrow(() -> new ResourceNotFoundException("Conversation", "id", conversationId));
    }

    private Conversation requireGroupOwnedBy(Long conversationId, User me) {
        requireMember(conversationId, me.getId());
        Conversation conversation = require(conversationId);
        if (conversation.getType() != ConversationType.GROUP) {
            throw new BadRequestException("Only groups can be changed");
        }
        if (!conversation.getCreatedBy().equals(me.getId())) {
            throw new AccessDeniedException("Only the person who created the group can change it");
        }
        return conversation;
    }

    private Message requireOwnMessage(Long messageId, Long userId) {
        Message message = messages.findById(messageId)
                .orElseThrow(() -> new ResourceNotFoundException("Message", "id", messageId));
        requireMember(message.getConversationId(), userId);
        if (!message.getSenderId().equals(userId) || message.getDeletedAt() != null) {
            throw new AccessDeniedException("You can only change your own messages");
        }
        return message;
    }

    private void requireContactable(Set<Long> userIds) {
        List<User> found = users.findAllById(userIds);
        if (found.size() != userIds.size() || !found.stream().allMatch(directory::isReachable)) {
            throw new BadRequestException("Someone in the list cannot be contacted");
        }
        if (chatKeys.findAllById(userIds).size() != userIds.size()) {
            throw new BadRequestException("Someone in the list has not set up secure messaging yet");
        }
    }

    private void requireCurrentKey(Conversation conversation, int keyVersion) {
        if (keyVersion != conversation.getKeyVersion() || needsRekey(conversation)) {
            throw new DuplicateResourceException("The conversation key is out of date. Please try again.");
        }
    }

    /** True when some active member cannot read the current key, or someone who left still can. */
    private boolean needsRekey(Conversation conversation) {
        if (conversation.getKeyVersion() == 0) {
            return true;
        }
        Set<Long> active = activeUserIds(conversation.getId());
        List<ConversationKey> current = conversationKeys.findByConversationIdAndKeyVersion(
                conversation.getId(), conversation.getKeyVersion());
        Map<Long, String> publicKeys = publicKeys(active);
        Set<Long> holders = current.stream()
                .filter(k -> k.getRecipientPublicKey().equals(publicKeys.get(k.getUserId())))
                .map(ConversationKey::getUserId)
                .collect(Collectors.toSet());
        return !holders.containsAll(active) || current.size() != active.size();
    }

    /** Active members whose accounts are still usable. */
    private Set<Long> activeUserIds(Long conversationId) {
        List<Long> ids = members.findByConversationIdAndLeftAtIsNull(conversationId).stream()
                .map(ConversationMember::getUserId).toList();
        return users.findAllById(ids).stream()
                .filter(User::isActive)
                .map(User::getId)
                .collect(Collectors.toCollection(TreeSet::new));
    }

    private Map<Long, String> publicKeys(Collection<Long> userIds) {
        return chatKeys.findAllById(userIds).stream()
                .collect(Collectors.toMap(ChatKey::getUserId, ChatKey::getPublicKey));
    }

    private Map<Long, Long> unreadCounts(Long userId) {
        return messages.countUnread(userId).stream()
                .collect(Collectors.toMap(row -> (Long) row[0], row -> (Long) row[1]));
    }

    private ConversationResponse toResponse(Conversation c, Long viewerId, long unread) {
        List<ConversationMember> current = members.findByConversationIdAndLeftAtIsNull(c.getId());
        List<ConversationKey> myKeys = conversationKeys.findByConversationIdAndUserId(c.getId(), viewerId);
        List<Long> ids = current.stream().map(ConversationMember::getUserId).toList();
        Map<Long, User> people = users.findAllById(ids).stream()
                .collect(Collectors.toMap(User::getId, Function.identity()));
        Map<Long, String> publicKeys = publicKeys(ids);

        List<Member> memberList = current.stream()
                .map(m -> {
                    User user = people.get(m.getUserId());
                    return new Member(user.getId(), user.getUsername(), ChatDirectory.displayName(user),
                            publicKeys.get(user.getId()), m.getLastReadMessageId(), user.isActive());
                })
                .toList();
        List<WrappedKey> keys = myKeys.stream()
                .map(k -> new WrappedKey(k.getKeyVersion(), k.getSenderId(), k.getSenderPublicKey(),
                        k.getWrappedKey(), k.getIv()))
                .toList();
        Instant joined = current.stream().filter(m -> m.getUserId().equals(viewerId))
                .map(ConversationMember::getJoinedAt).findFirst().orElse(Instant.MAX);
        MessageResponse last = messages.findFirstByConversationIdOrderByIdDesc(c.getId())
                .filter(m -> !m.getCreatedAt().isBefore(joined))
                .map(MessagingServiceImpl::toResponse)
                .orElse(null);
        return new ConversationResponse(c.getId(), c.getType(), c.getName(), c.getCreatedBy(),
                c.getKeyVersion(), needsRekey(c), unread, c.getLastMessageAt(), memberList, keys, last);
    }

    private static MessageResponse toResponse(Message m) {
        return new MessageResponse(m.getId(), m.getConversationId(), m.getSenderId(), m.getKeyVersion(),
                m.getIv(), m.getCiphertext(), m.getAttachmentId(), m.getCreatedAt(), m.getEditedAt(),
                m.getDeletedAt() != null);
    }

    private void notifyChanged(Long conversationId, Collection<Long> userIds) {
        hub.publish(userIds, "conversation", Map.of("conversationId", conversationId));
    }

    private void notifyMessageChanged(Message message) {
        hub.publish(activeUserIds(message.getConversationId()), "message-changed",
                Map.of("conversationId", message.getConversationId(), "messageId", message.getId()));
    }
}
