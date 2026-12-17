package com.hrm.payroll.service.impl;

import com.hrm.payroll.config.LiveKitProperties;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.Date;
import java.util.List;
import java.util.Map;
import java.util.OptionalInt;

/** Access tokens for browsers, and the few room operations this application needs. */
@Slf4j
@Component
@EnableConfigurationProperties(LiveKitProperties.class)
public class LiveKitClient {

    /** Only needed to connect; an established call is not cut off when it expires. */
    private static final Duration JOIN_TOKEN_LIFETIME = Duration.ofMinutes(5);

    private final LiveKitProperties properties;
    private final RestClient rest;

    public LiveKitClient(LiveKitProperties properties) {
        this.properties = properties;
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(Duration.ofSeconds(3));
        factory.setReadTimeout(Duration.ofSeconds(5));
        this.rest = RestClient.builder().requestFactory(factory).build();
    }

    public boolean enabled() {
        return properties.enabled();
    }

    public String publicUrl() {
        return properties.publicUrl() == null ? "" : properties.publicUrl();
    }

    public String joinToken(String room, String identity, String name) {
        return token(identity, name, JOIN_TOKEN_LIFETIME,
                Map.of("room", room, "roomJoin", true, "canPublish", true, "canSubscribe", true));
    }

    public void createRoom(String room, int maxParticipants) {
        post("CreateRoom", Map.of("roomCreate", true),
                Map.of("name", room, "empty_timeout", 60, "max_participants", maxParticipants));
    }

    /** Best effort: a room that is already gone is fine, and empty rooms close by themselves. */
    public void deleteRoom(String room) {
        try {
            post("DeleteRoom", Map.of("roomCreate", true), Map.of("room", room));
        } catch (RestClientException ex) {
            log.debug("Could not delete room {}: {}", room, ex.getMessage());
        }
    }

    public void removeParticipant(String room, String identity) {
        try {
            post("RemoveParticipant", Map.of("roomAdmin", true, "room", room),
                    Map.of("room", room, "identity", identity));
        } catch (RestClientException ex) {
            log.debug("Could not remove {} from {}: {}", identity, room, ex.getMessage());
        }
    }

    /** How many are in the room, or empty when LiveKit cannot be asked. */
    public OptionalInt participantCount(String room) {
        try {
            Map<?, ?> body = post("ListParticipants", Map.of("roomAdmin", true, "room", room),
                    Map.of("room", room));
            Object participants = body == null ? null : body.get("participants");
            return OptionalInt.of(participants instanceof List<?> list ? list.size() : 0);
        } catch (HttpClientErrorException.NotFound ex) {
            return OptionalInt.of(0);
        } catch (RestClientException ex) {
            log.warn("LiveKit is not reachable: {}", ex.getMessage());
            return OptionalInt.empty();
        }
    }

    private Map<?, ?> post(String method, Map<String, Object> grant, Map<String, Object> body) {
        return rest.post()
                .uri(properties.apiUrl() + "/twirp/livekit.RoomService/" + method)
                .header("Authorization", "Bearer " + token("hrm-backend", null, Duration.ofMinutes(1), grant))
                .contentType(MediaType.APPLICATION_JSON)
                .body(body)
                .retrieve()
                .body(Map.class);
    }

    private String token(String identity, String name, Duration lifetime, Map<String, Object> grant) {
        Instant now = Instant.now();
        var builder = Jwts.builder()
                .issuer(properties.apiKey())
                .subject(identity)
                .notBefore(Date.from(now.minusSeconds(10)))
                .expiration(Date.from(now.plus(lifetime)))
                .claim("video", grant);
        if (name != null) {
            builder.claim("name", name);
        }
        return builder
                .signWith(Keys.hmacShaKeyFor(properties.apiSecret().getBytes(StandardCharsets.UTF_8)),
                        Jwts.SIG.HS256)
                .compact();
    }
}
