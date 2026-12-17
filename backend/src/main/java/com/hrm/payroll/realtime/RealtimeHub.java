package com.hrm.payroll.realtime;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.io.IOException;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Server-sent events to signed-in browsers. Events carry ids only; the browser then fetches what
 * changed through the normal, authorised API.
 *
 * Connections are kept in memory, which is right for one backend instance. Running several would
 * need the events relayed between them, for example over Redis publish/subscribe.
 */
@Component
public class RealtimeHub {

    /** A stream ends after this long, so the browser reconnects and is authenticated again. */
    private static final long STREAM_LIFETIME_MS = 10 * 60 * 1000L;
    private static final int MAX_STREAMS_PER_USER = 5;

    private final Map<Long, List<SseEmitter>> streams = new ConcurrentHashMap<>();
    private final ExecutorService sender = Executors.newVirtualThreadPerTaskExecutor();

    public SseEmitter open(Long userId) {
        SseEmitter emitter = new SseEmitter(STREAM_LIFETIME_MS);
        List<SseEmitter> mine = streams.computeIfAbsent(userId, id -> new CopyOnWriteArrayList<>());
        mine.add(emitter);
        while (mine.size() > MAX_STREAMS_PER_USER) {
            mine.remove(0).complete();
        }
        emitter.onCompletion(() -> mine.remove(emitter));
        emitter.onTimeout(emitter::complete);
        emitter.onError(error -> mine.remove(emitter));
        send(mine, emitter, SseEmitter.event().name("ready").data("{}"));
        return emitter;
    }

    public boolean isConnected(Long userId) {
        List<SseEmitter> mine = streams.get(userId);
        return mine != null && !mine.isEmpty();
    }

    /** Sends after the current transaction commits, so a browser never fetches before the data is there. */
    public void publish(Collection<Long> userIds, String event, Map<String, ?> data) {
        List<Long> recipients = List.copyOf(userIds);
        afterCommit(() -> recipients.forEach(userId -> {
            List<SseEmitter> mine = streams.get(userId);
            if (mine != null) {
                mine.forEach(emitter -> sender.execute(() ->
                        send(mine, emitter, SseEmitter.event().name(event).data(data))));
            }
        }));
    }

    public static void afterCommit(Runnable action) {
        if (!TransactionSynchronizationManager.isSynchronizationActive()) {
            action.run();
            return;
        }
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                action.run();
            }
        });
    }

    /** Keeps proxies from closing a quiet connection, and finds the dead ones. */
    @Scheduled(fixedDelay = 20_000)
    void heartbeat() {
        streams.values().forEach(mine -> mine.forEach(emitter ->
                sender.execute(() -> send(mine, emitter, SseEmitter.event().comment("ping")))));
    }

    private void send(List<SseEmitter> mine, SseEmitter emitter, SseEmitter.SseEventBuilder event) {
        try {
            emitter.send(event);
        } catch (IOException | IllegalStateException ex) {
            mine.remove(emitter);
        }
    }
}
