package com.hrm.payroll.service.impl;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.hrm.payroll.config.PushProperties;
import com.hrm.payroll.dto.PushDtos.PushConfig;
import com.hrm.payroll.dto.PushDtos.SubscribeRequest;
import com.hrm.payroll.entity.PushSubscription;
import com.hrm.payroll.exception.BadRequestException;
import com.hrm.payroll.realtime.RealtimeHub;
import com.hrm.payroll.repository.PushSubscriptionRepository;
import com.hrm.payroll.service.ChatDirectory;
import com.hrm.payroll.service.PushService;
import io.jsonwebtoken.Jwts;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.security.interfaces.ECPrivateKey;
import java.time.Duration;
import java.time.Instant;
import java.util.*;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

@Slf4j
@Service
@Transactional
@EnableConfigurationProperties(PushProperties.class)
public class PushServiceImpl implements PushService {

    /**
     * The browser makers' push services. The endpoint comes from the client, so anything else is
     * refused: otherwise the server could be made to send requests to internal addresses.
     */
    private static final List<String> PUSH_HOSTS = List.of(
            "fcm.googleapis.com", "push.services.mozilla.com", "push.apple.com", "notify.windows.com");

    private final PushProperties properties;
    private final PushSubscriptionRepository subscriptions;
    private final ChatDirectory directory;
    private final ObjectMapper objectMapper;
    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();
    private final ExecutorService sender = Executors.newVirtualThreadPerTaskExecutor();

    public PushServiceImpl(PushProperties properties, PushSubscriptionRepository subscriptions,
                           ChatDirectory directory, ObjectMapper objectMapper) {
        this.properties = properties;
        this.subscriptions = subscriptions;
        this.directory = directory;
        this.objectMapper = objectMapper;
    }

    @Override
    @Transactional(readOnly = true)
    public PushConfig config() {
        return new PushConfig(properties.enabled() ? properties.publicKey() : null);
    }

    @Override
    public void subscribe(String username, SubscribeRequest request) {
        if (!isPushService(request.endpoint())) {
            throw new BadRequestException("Unsupported push service");
        }
        Long userId = directory.require(username).getId();
        // A browser has one endpoint; whoever signed in there last is the one to notify.
        PushSubscription subscription = subscriptions.findByEndpoint(request.endpoint())
                .orElseGet(() -> PushSubscription.builder()
                        .endpoint(request.endpoint()).createdAt(Instant.now()).build());
        subscription.setUserId(userId);
        subscription.setP256dh(request.p256dh());
        subscription.setAuth(request.auth());
        subscriptions.save(subscription);
    }

    @Override
    public void unsubscribe(String username, String endpoint) {
        Long userId = directory.require(username).getId();
        subscriptions.findByEndpoint(endpoint)
                .filter(s -> s.getUserId().equals(userId))
                .ifPresent(subscriptions::delete);
    }

    @Override
    public void notify(Collection<Long> userIds, String type, String title, String body) {
        if (!properties.enabled() || userIds.isEmpty()) {
            return;
        }
        List<PushSubscription> targets = userIds.stream()
                .flatMap(id -> subscriptions.findByUserId(id).stream()).toList();
        if (targets.isEmpty()) {
            return;
        }
        byte[] payload;
        try {
            payload = objectMapper.writeValueAsBytes(Map.of("type", type, "title", title, "body", body));
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException(ex);
        }
        int ttl = "call".equals(type) ? 45 : 24 * 60 * 60;
        RealtimeHub.afterCommit(() -> targets.forEach(target ->
                sender.execute(() -> send(target, payload, ttl))));
    }

    static boolean isPushService(String endpoint) {
        try {
            URI uri = URI.create(endpoint);
            String host = uri.getHost();
            return "https".equals(uri.getScheme()) && host != null && uri.getUserInfo() == null
                    && PUSH_HOSTS.stream().anyMatch(h -> host.equals(h) || host.endsWith("." + h));
        } catch (IllegalArgumentException ex) {
            return false;
        }
    }

    private void send(PushSubscription target, byte[] payload, int ttl) {
        try {
            Base64.Decoder decoder = Base64.getUrlDecoder();
            byte[] body = WebPushCrypto.encrypt(payload,
                    decoder.decode(target.getP256dh()), decoder.decode(target.getAuth()));
            URI endpoint = URI.create(target.getEndpoint());
            HttpRequest request = HttpRequest.newBuilder(endpoint)
                    .timeout(Duration.ofSeconds(10))
                    .header("Authorization", vapid(endpoint))
                    .header("Content-Encoding", "aes128gcm")
                    .header("Content-Type", "application/octet-stream")
                    .header("TTL", String.valueOf(ttl))
                    .header("Urgency", "high")
                    .POST(HttpRequest.BodyPublishers.ofByteArray(body))
                    .build();
            int status = http.send(request, HttpResponse.BodyHandlers.discarding()).statusCode();
            if (status == 404 || status == 410) {
                subscriptions.deleteById(target.getId());
            } else if (status >= 300) {
                log.warn("Push service {} answered {}", endpoint.getHost(), status);
            }
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
        } catch (Exception ex) {
            log.warn("Push notification failed: {}", ex.getMessage());
        }
    }

    private String vapid(URI endpoint) throws Exception {
        ECPrivateKey key = (ECPrivateKey) WebPushCrypto.privateKey(
                Base64.getUrlDecoder().decode(properties.privateKey()));
        String token = Jwts.builder()
                .claim("aud", endpoint.getScheme() + "://" + endpoint.getHost())
                .subject(properties.subject())
                .expiration(Date.from(Instant.now().plus(Duration.ofHours(1))))
                .signWith(key, Jwts.SIG.ES256)
                .compact();
        return "vapid t=" + token + ", k=" + properties.publicKey();
    }
}
