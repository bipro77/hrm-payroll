package com.hrm.payroll.service.impl;

import com.hrm.payroll.dto.CallDtos.*;
import com.hrm.payroll.dto.PagedResponse;
import com.hrm.payroll.entity.*;
import com.hrm.payroll.enums.CallStatus;
import com.hrm.payroll.enums.ConversationType;
import com.hrm.payroll.enums.ParticipantStatus;
import com.hrm.payroll.exception.BadRequestException;
import com.hrm.payroll.exception.ResourceNotFoundException;
import com.hrm.payroll.realtime.RealtimeHub;
import com.hrm.payroll.repository.*;
import com.hrm.payroll.security.ActionLimiter;
import com.hrm.payroll.service.CallService;
import com.hrm.payroll.service.ChatDirectory;
import com.hrm.payroll.service.PushService;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.scheduling.annotation.Scheduled;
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
public class CallServiceImpl implements CallService {

    private static final Duration RING_TIMEOUT = Duration.ofSeconds(45);
    private static final Duration EMPTY_ROOM_GRACE = Duration.ofSeconds(60);

    private final CallRepository calls;
    private final CallParticipantRepository participants;
    private final ConversationRepository conversations;
    private final ConversationMemberRepository members;
    private final UserRepository users;
    private final ChatDirectory directory;
    private final ActionLimiter limiter;
    private final RealtimeHub hub;
    private final PushService push;
    private final LiveKitClient liveKit;

    @Override
    public JoinResponse start(String username, StartCallRequest request) {
        User me = directory.require(username);
        requireEnabled();
        requireMember(request.conversationId(), me.getId());
        // Held until commit, so two people pressing the button at once end up in one call.
        Conversation conversation = conversations.lockById(request.conversationId()).orElseThrow();

        Optional<Call> running = calls.findByConversationIdAndStatusNot(conversation.getId(), CallStatus.ENDED);
        if (running.isPresent()) {
            return enter(running.get(), conversation, me);
        }
        if (conversation.getKeyVersion() == 0) {
            throw new BadRequestException("The conversation has no encryption key yet");
        }
        limiter.check("call", me.getId(), 10, Duration.ofMinutes(1));

        List<User> invited = users.findAllById(members.findByConversationIdAndLeftAtIsNull(conversation.getId())
                        .stream().map(ConversationMember::getUserId).toList())
                .stream().filter(directory::isReachable).toList();
        if (invited.size() < 2) {
            throw new BadRequestException("There is nobody to call");
        }
        Call call = calls.save(Call.builder()
                .conversationId(conversation.getId())
                .startedBy(me.getId())
                .video(request.video())
                .status(CallStatus.RINGING)
                .keyVersion(conversation.getKeyVersion())
                .createdAt(Instant.now())
                .build());
        invited.forEach(user -> participants.save(CallParticipant.builder()
                .callId(call.getId()).userId(user.getId()).status(ParticipantStatus.INVITED).build()));

        JoinResponse response = enter(call, conversation, me);
        push.notify(invited.stream().map(User::getId).filter(id -> !id.equals(me.getId())).toList(),
                "call", "PayCore", ChatDirectory.displayName(me) + " is calling you");
        return response;
    }

    @Override
    public JoinResponse join(String username, Long callId) {
        User me = directory.require(username);
        requireEnabled();
        Call call = requireCall(callId);
        requireMember(call.getConversationId(), me.getId());
        Conversation conversation = conversations.lockById(call.getConversationId()).orElseThrow();
        if (call.getStatus() == CallStatus.ENDED) {
            throw new BadRequestException("The call has ended");
        }
        return enter(call, conversation, me);
    }

    @Override
    public void decline(String username, Long callId) {
        User me = directory.require(username);
        Call call = requireCall(callId);
        CallParticipant mine = requireParticipant(callId, me.getId());
        if (call.getStatus() == CallStatus.ENDED || mine.getStatus() != ParticipantStatus.INVITED) {
            return;
        }
        mine.setStatus(ParticipantStatus.DECLINED);
        if (isDirect(call)) {
            end(call);
        } else {
            publish(call);
        }
    }

    @Override
    public void leave(String username, Long callId) {
        User me = directory.require(username);
        Call call = requireCall(callId);
        CallParticipant mine = requireParticipant(callId, me.getId());
        if (call.getStatus() == CallStatus.ENDED || mine.getStatus() != ParticipantStatus.JOINED) {
            return;
        }
        markLeft(mine);
        endIfOver(call);
    }

    @Override
    @Transactional(readOnly = true)
    public List<CallResponse> live(String username) {
        User me = directory.require(username);
        return toResponses(calls.findLiveForUser(me.getId()), me.getId());
    }

    @Override
    @Transactional(readOnly = true)
    public PagedResponse<CallResponse> history(String username, int page, int size) {
        User me = directory.require(username);
        Page<Call> result = calls.findHistory(me.getId(),
                PageRequest.of(Math.max(page, 0), Math.clamp(size, 1, 100)));
        return PagedResponse.<CallResponse>builder()
                .content(toResponses(result.getContent(), me.getId()))
                .page(result.getNumber())
                .size(result.getSize())
                .totalElements(result.getTotalElements())
                .totalPages(result.getTotalPages())
                .build();
    }

    @Override
    public void removeFromLiveCall(Long conversationId, Long userId) {
        calls.findByConversationIdAndStatusNot(conversationId, CallStatus.ENDED).ifPresent(call ->
                participants.findByCallId(call.getId()).stream()
                        .filter(p -> p.getUserId().equals(userId))
                        .findFirst()
                        .ifPresent(participant -> {
                            markLeft(participant);
                            RealtimeHub.afterCommit(() ->
                                    liveKit.removeParticipant(room(call), String.valueOf(userId)));
                            endIfOver(call);
                        }));
    }

    /** Stops unanswered ringing, and closes calls whose browsers vanished without saying goodbye. */
    @Scheduled(fixedDelay = 15_000)
    public void closeAbandonedCalls() {
        Instant now = Instant.now();
        for (Call call : calls.findByStatusNot(CallStatus.ENDED)) {
            if (call.getStatus() == CallStatus.RINGING && call.getCreatedAt().isBefore(now.minus(RING_TIMEOUT))) {
                end(call);
            } else if (call.getCreatedAt().isBefore(now.minus(EMPTY_ROOM_GRACE))) {
                OptionalInt inRoom = liveKit.participantCount(room(call));
                if (inRoom.isPresent() && inRoom.getAsInt() == 0) {
                    end(call);
                }
            }
        }
    }

    // ── Helpers ──────────────────────────────────────────────────────────────

    private JoinResponse enter(Call call, Conversation conversation, User me) {
        CallParticipant mine = participants.findByCallId(call.getId()).stream()
                .filter(p -> p.getUserId().equals(me.getId()))
                .findFirst()
                // Someone added to the group while the call was already running.
                .orElseGet(() -> CallParticipant.builder().callId(call.getId()).userId(me.getId()).build());
        mine.setStatus(ParticipantStatus.JOINED);
        mine.setJoinedAt(Instant.now());
        mine.setLeftAt(null);
        participants.save(mine);

        if (call.getStatus() == CallStatus.RINGING && !call.getStartedBy().equals(me.getId())) {
            call.setStatus(CallStatus.ONGOING);
            call.setAnsweredAt(Instant.now());
        }
        liveKit.createRoom(room(call), MessagingServiceImpl.MAX_MEMBERS);
        publish(call);
        String token = liveKit.joinToken(room(call), String.valueOf(me.getId()), ChatDirectory.displayName(me));
        return new JoinResponse(toResponses(List.of(call), me.getId()).getFirst(), liveKit.publicUrl(), token);
    }

    private void endIfOver(Call call) {
        boolean nobodyIn = participants.findByCallId(call.getId()).stream()
                .noneMatch(p -> p.getStatus() == ParticipantStatus.JOINED);
        if (nobodyIn || isDirect(call)) {
            end(call);
        } else {
            publish(call);
        }
    }

    private void end(Call call) {
        Instant now = Instant.now();
        call.setStatus(CallStatus.ENDED);
        call.setEndedAt(now);
        participants.findByCallId(call.getId()).forEach(p -> {
            if (p.getStatus() == ParticipantStatus.INVITED) {
                p.setStatus(ParticipantStatus.MISSED);
            } else if (p.getStatus() == ParticipantStatus.JOINED) {
                markLeft(p);
            }
        });
        calls.save(call);
        String room = room(call);
        RealtimeHub.afterCommit(() -> liveKit.deleteRoom(room));
        publish(call);
    }

    private static void markLeft(CallParticipant participant) {
        participant.setStatus(ParticipantStatus.LEFT);
        participant.setLeftAt(Instant.now());
    }

    private void publish(Call call) {
        List<Long> everyone = participants.findByCallId(call.getId()).stream()
                .map(CallParticipant::getUserId).toList();
        hub.publish(everyone, "call", Map.of("callId", call.getId(), "conversationId", call.getConversationId()));
    }

    private List<CallResponse> toResponses(List<Call> list, Long viewerId) {
        if (list.isEmpty()) {
            return List.of();
        }
        Map<Long, List<CallParticipant>> byCall = participants
                .findByCallIdIn(list.stream().map(Call::getId).toList()).stream()
                .collect(Collectors.groupingBy(CallParticipant::getCallId));
        Map<Long, User> people = users.findAllById(byCall.values().stream()
                        .flatMap(List::stream).map(CallParticipant::getUserId).distinct().toList())
                .stream().collect(Collectors.toMap(User::getId, Function.identity()));
        Map<Long, Conversation> rooms = conversations
                .findAllById(list.stream().map(Call::getConversationId).distinct().toList())
                .stream().collect(Collectors.toMap(Conversation::getId, Function.identity()));

        return list.stream().map(call -> {
            Conversation conversation = rooms.get(call.getConversationId());
            boolean group = conversation.getType() == ConversationType.GROUP;
            List<Participant> who = byCall.getOrDefault(call.getId(), List.of()).stream()
                    .map(p -> new Participant(p.getUserId(),
                            ChatDirectory.displayName(people.get(p.getUserId())), p.getStatus()))
                    .toList();
            String title = group ? conversation.getName() : who.stream()
                    .filter(p -> !p.userId().equals(viewerId))
                    .map(Participant::name).findFirst().orElse("Call");
            return new CallResponse(call.getId(), call.getConversationId(), title, group, call.isVideo(),
                    call.getStatus(), call.getStartedBy(), call.getKeyVersion(), call.getCreatedAt(),
                    call.getAnsweredAt(), call.getEndedAt(), who);
        }).toList();
    }

    private boolean isDirect(Call call) {
        return conversations.findById(call.getConversationId()).orElseThrow().getType() == ConversationType.DIRECT;
    }

    private static String room(Call call) {
        return "call-" + call.getId();
    }

    private void requireEnabled() {
        if (!liveKit.enabled()) {
            throw new BadRequestException("Calls are not set up on this server");
        }
    }

    private Call requireCall(Long id) {
        return calls.findById(id).orElseThrow(() -> new ResourceNotFoundException("Call", "id", id));
    }

    private CallParticipant requireParticipant(Long callId, Long userId) {
        return participants.findByCallId(callId).stream()
                .filter(p -> p.getUserId().equals(userId))
                .findFirst()
                .orElseThrow(() -> new ResourceNotFoundException("Call", "id", callId));
    }

    private void requireMember(Long conversationId, Long userId) {
        members.findByConversationIdAndUserId(conversationId, userId)
                .filter(m -> m.getLeftAt() == null)
                .orElseThrow(() -> new ResourceNotFoundException("Conversation", "id", conversationId));
    }
}
