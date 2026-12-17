package com.hrm.payroll;

import com.hrm.payroll.entity.Role;
import com.hrm.payroll.entity.User;
import com.hrm.payroll.repository.UserRepository;
import com.hrm.payroll.service.EmailService;
import com.hrm.payroll.service.impl.LiveKitClient;
import com.hrm.payroll.support.FullStackTestBase;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.http.*;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.OptionalInt;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

/** Messaging and calls through the real API, database and Redis. Only the media server is faked. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = FullStackTestBase.NO_ENV_FILE)
class MessagingIntegrationTest extends FullStackTestBase {

    private static final String PASSWORD = "Chat#Test1Pass";

    @Autowired private TestRestTemplate rest;
    @Autowired private UserRepository users;
    @Autowired private PasswordEncoder encoder;

    @MockitoBean private EmailService emailService;
    @MockitoBean private LiveKitClient liveKit;

    private Person anna;
    private Person babul;
    private Person chitra;

    private record Person(Long id, String token) {
    }

    @BeforeEach
    void people() {
        when(liveKit.enabled()).thenReturn(true);
        when(liveKit.publicUrl()).thenReturn("");
        when(liveKit.joinToken(any(), any(), any())).thenReturn("media-token");
        when(liveKit.participantCount(any())).thenReturn(OptionalInt.empty());
        anna = person("anna");
        babul = person("babul");
        chitra = person("chitra");
    }

    private Person person(String name) {
        User user = users.findByUsername(name).orElseGet(() -> users.save(User.builder()
                .username(name).email(name + "@example.test").password(encoder.encode(PASSWORD))
                .role(Role.EMPLOYEE).build()));
        ResponseEntity<Map> login = rest.postForEntity("/api/auth/login",
                Map.of("username", name, "password", PASSWORD), Map.class);
        Person person = new Person(user.getId(), (String) login.getBody().get("token"));
        call(person, HttpMethod.PUT, "/api/messaging/keys/me", Map.of("publicKey", key(name),
                "wrappedPrivateKey", "AAAA", "salt", "AAAA", "iv", "AAAA", "iterations", 600000));
        return person;
    }

    private static String key(String name) {
        return "PUBLICKEY" + name;
    }

    private ResponseEntity<Map> call(Person who, HttpMethod method, String path, Object body) {
        HttpHeaders headers = new HttpHeaders();
        headers.setBearerAuth(who.token());
        headers.setContentType(MediaType.APPLICATION_JSON);
        return rest.exchange(path, method, new HttpEntity<>(body, headers), Map.class);
    }

    private long conversation(Person creator, String type, String name, Person... others) {
        var body = new java.util.HashMap<String, Object>();
        body.put("type", type);
        body.put("name", name);
        body.put("memberIds", java.util.Arrays.stream(others).map(Person::id).toList());
        ResponseEntity<Map> response = call(creator, HttpMethod.POST, "/api/messaging/conversations", body);
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        return ((Number) response.getBody().get("id")).longValue();
    }

    private ResponseEntity<Map> rotate(Person who, long conversation, int version, Map<Person, String> holders) {
        List<Map<String, Object>> keys = new ArrayList<>();
        holders.forEach((person, name) -> keys.add(Map.of("userId", person.id(), "publicKey", key(name),
                "wrappedKey", "AAAA", "iv", "AAAA")));
        return call(who, HttpMethod.POST, "/api/messaging/conversations/" + conversation + "/keys",
                Map.of("keyVersion", version, "keys", keys));
    }

    private ResponseEntity<Map> send(Person who, long conversation, int version) {
        return call(who, HttpMethod.POST, "/api/messaging/conversations/" + conversation + "/messages",
                Map.of("keyVersion", version, "iv", "AAAA", "ciphertext", "c2VjcmV0"));
    }

    @Test
    void aMessageNeedsACurrentKeyAndOutsidersSeeNothing() {
        long id = conversation(anna, "DIRECT", null, babul);
        assertThat(conversation(babul, "DIRECT", null, anna)).isEqualTo(id);

        assertThat(send(anna, id, 1).getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
        assertThat(rotate(anna, id, 1, Map.of(anna, "anna")).getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
        assertThat(rotate(anna, id, 1, Map.of(anna, "anna", babul, "babul")).getStatusCode())
                .isEqualTo(HttpStatus.OK);

        ResponseEntity<Map> sent = send(anna, id, 1);
        assertThat(sent.getStatusCode()).isEqualTo(HttpStatus.OK);
        Object messageId = sent.getBody().get("id");

        assertThat(call(babul, HttpMethod.GET, "/api/messaging/conversations/" + id, null)
                .getBody().get("unread")).isEqualTo(1);
        call(babul, HttpMethod.PUT, "/api/messaging/conversations/" + id + "/read", Map.of("messageId", messageId));
        assertThat(call(babul, HttpMethod.GET, "/api/messaging/conversations/" + id, null)
                .getBody().get("unread")).isEqualTo(0);

        assertThat(call(chitra, HttpMethod.GET, "/api/messaging/conversations/" + id, null).getStatusCode())
                .isEqualTo(HttpStatus.NOT_FOUND);
        assertThat(send(chitra, id, 1).getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
        assertThat(call(babul, HttpMethod.DELETE, "/api/messaging/messages/" + messageId, null).getStatusCode())
                .isEqualTo(HttpStatus.FORBIDDEN);
        ResponseEntity<Map> deleted = call(anna, HttpMethod.DELETE, "/api/messaging/messages/" + messageId, null);
        assertThat(deleted.getBody().get("ciphertext")).isNull();
        assertThat(deleted.getBody().get("deleted")).isEqualTo(true);
    }

    @Test
    void removingSomeoneFromAGroupForcesANewKey() {
        long id = conversation(anna, "GROUP", "Payroll team", babul, chitra);
        rotate(anna, id, 1, Map.of(anna, "anna", babul, "babul", chitra, "chitra"));
        assertThat(send(chitra, id, 1).getStatusCode()).isEqualTo(HttpStatus.OK);

        assertThat(call(babul, HttpMethod.DELETE,
                "/api/messaging/conversations/" + id + "/members/" + chitra.id(), null).getStatusCode())
                .isEqualTo(HttpStatus.FORBIDDEN);
        assertThat(call(anna, HttpMethod.DELETE,
                "/api/messaging/conversations/" + id + "/members/" + chitra.id(), null).getStatusCode())
                .isEqualTo(HttpStatus.NO_CONTENT);

        assertThat(send(anna, id, 1).getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
        assertThat(send(chitra, id, 1).getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
        rotate(anna, id, 2, Map.of(anna, "anna", babul, "babul"));
        assertThat(send(anna, id, 2).getStatusCode()).isEqualTo(HttpStatus.OK);
    }

    @Test
    void aDirectCallRingsIsAnsweredAndEndsForBoth() {
        long id = conversation(anna, "DIRECT", null, chitra);
        rotate(anna, id, 1, Map.of(anna, "anna", chitra, "chitra"));

        ResponseEntity<Map> started = call(anna, HttpMethod.POST, "/api/calls",
                Map.of("conversationId", id, "video", true));
        assertThat(started.getStatusCode()).isEqualTo(HttpStatus.OK);
        Map<?, ?> ringing = (Map<?, ?>) started.getBody().get("call");
        assertThat(ringing.get("status")).isEqualTo("RINGING");
        Object callId = ringing.get("id");

        assertThat(call(babul, HttpMethod.POST, "/api/calls/" + callId + "/join", null).getStatusCode())
                .isEqualTo(HttpStatus.NOT_FOUND);
        ResponseEntity<Map> joined = call(chitra, HttpMethod.POST, "/api/calls/" + callId + "/join", null);
        assertThat(((Map<?, ?>) joined.getBody().get("call")).get("status")).isEqualTo("ONGOING");

        call(chitra, HttpMethod.POST, "/api/calls/" + callId + "/leave", null);
        Map<?, ?> history = call(anna, HttpMethod.GET, "/api/calls", null).getBody();
        assertThat(((Map<?, ?>) ((List<?>) history.get("content")).getFirst()).get("status")).isEqualTo("ENDED");
    }

    @Test
    void thePushEndpointMustBelongToAPushService() {
        assertThat(call(anna, HttpMethod.POST, "/api/push/subscribe",
                Map.of("endpoint", "https://hrm-db:5432/x", "p256dh", "AAAA", "auth", "AAAA")).getStatusCode())
                .isEqualTo(HttpStatus.BAD_REQUEST);
    }
}
