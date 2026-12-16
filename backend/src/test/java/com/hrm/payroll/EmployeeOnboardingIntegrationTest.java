package com.hrm.payroll;

import com.hrm.payroll.repository.PasswordResetTokenRepository;
import com.hrm.payroll.repository.UserRepository;
import com.hrm.payroll.service.EmailService;
import com.hrm.payroll.support.FullStackTestBase;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.resttestclient.TestRestTemplate;
import org.springframework.boot.resttestclient.autoconfigure.AutoConfigureTestRestTemplate;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The whole onboarding journey over HTTP against real PostgreSQL: an account created by HR cannot
 * log in until its owner chooses a password from the invitation link, after which the employee
 * is linked and can use the self-service endpoints.
 */
@AutoConfigureTestRestTemplate
@SpringBootTest(
        webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = FullStackTestBase.NO_ENV_FILE)
class EmployeeOnboardingIntegrationTest extends FullStackTestBase {

    private static final String ADMIN = "test.admin";
    private static final String ADMIN_PASSWORD = "Admin#Test1Pass";
    private static final String NEW_PASSWORD = "Fresh#Pass123";

    @Autowired private TestRestTemplate rest;
    @Autowired private UserRepository userRepository;
    @Autowired private PasswordResetTokenRepository tokenRepository;

    // The real SMTP server is not available in tests.
    @MockitoBean private EmailService emailService;

    private ResponseEntity<Map> login(String username, String password) {
        return rest.postForEntity("/api/auth/login",
                Map.of("username", username, "password", password), Map.class);
    }

    private HttpHeaders bearer(String token) {
        HttpHeaders headers = new HttpHeaders();
        headers.setBearerAuth(token);
        headers.setContentType(MediaType.APPLICATION_JSON);
        return headers;
    }

    @Test
    void anEmployeeCreatedByHrChoosesAPasswordThroughTheInvitationAndThenUsesTheirAccount() {
        String adminToken = (String) login(ADMIN, ADMIN_PASSWORD).getBody().get("token");

        // 1. HR adds the employee together with a login account.
        ResponseEntity<Map> created = rest.exchange("/api/employees/onboard", HttpMethod.POST,
                new HttpEntity<>(Map.of(
                        "name", "Journey Test", "email", "Journey.Test@example.test",
                        "department", "QA", "designation", "Tester", "salary", 40000,
                        "createAccount", true), bearer(adminToken)), Map.class);
        assertThat(created.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        assertThat(created.getBody().get("username")).isEqualTo("journey.test@example.test");
        assertThat(created.getBody().get("invitationSent")).isEqualTo(true);

        // 2. Nobody can log in before a password is chosen, whatever they guess.
        assertThat(login("journey.test@example.test", NEW_PASSWORD).getStatusCode())
                .isEqualTo(HttpStatus.UNAUTHORIZED);

        // 3. The employee follows the link from the email.
        var user = userRepository.findByUsername("journey.test@example.test").orElseThrow();
        assertThat(user.isPasswordSet()).isFalse();
        String token = tokenRepository.findAll().stream()
                .filter(t -> t.getUser().getId().equals(user.getId()))
                .findFirst().orElseThrow().getToken();
        ResponseEntity<Map> reset = rest.postForEntity("/api/auth/reset-password",
                Map.of("token", token, "newPassword", NEW_PASSWORD), Map.class);
        assertThat(reset.getStatusCode()).isEqualTo(HttpStatus.OK);

        // 4. They can now log in and the account is linked to their employee record.
        ResponseEntity<Map> session = login("journey.test@example.test", NEW_PASSWORD);
        assertThat(session.getStatusCode()).isEqualTo(HttpStatus.OK);
        ResponseEntity<Map> myLeaves = rest.exchange("/api/leaves/my", HttpMethod.GET,
                new HttpEntity<>(bearer((String) session.getBody().get("token"))), Map.class);
        assertThat(myLeaves.getStatusCode()).as("not 'not linked to an employee profile'")
                .isEqualTo(HttpStatus.OK);

        // 5. The invitation can no longer be resent.
        ResponseEntity<Map> resend = rest.exchange(
                "/api/employees/" + ((Map) created.getBody().get("employee")).get("id") + "/invitation",
                HttpMethod.POST, new HttpEntity<>(bearer(adminToken)), Map.class);
        assertThat(resend.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
    }

    @Test
    void anEmployeeAddedWithoutAnAccountCanGetOneLater() {
        String adminToken = (String) login(ADMIN, ADMIN_PASSWORD).getBody().get("token");

        // An employee created the old way has no login.
        ResponseEntity<Map> created = rest.exchange("/api/employees", HttpMethod.POST,
                new HttpEntity<>(Map.of("name", "Late Account", "email", "late.account@example.test"),
                        bearer(adminToken)), Map.class);
        assertThat(created.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        Object id = created.getBody().get("id");

        ResponseEntity<Map> account = rest.exchange("/api/employees/" + id + "/account", HttpMethod.POST,
                new HttpEntity<>(bearer(adminToken)), Map.class);
        assertThat(account.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        assertThat(account.getBody().get("username")).isEqualTo("late.account@example.test");

        // A second attempt is refused.
        ResponseEntity<Map> again = rest.exchange("/api/employees/" + id + "/account", HttpMethod.POST,
                new HttpEntity<>(bearer(adminToken)), Map.class);
        assertThat(again.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);

        // The employee can choose a password and use the self-service endpoints.
        var user = userRepository.findByUsername("late.account@example.test").orElseThrow();
        String token = tokenRepository.findAll().stream()
                .filter(t -> t.getUser().getId().equals(user.getId()))
                .findFirst().orElseThrow().getToken();
        assertThat(rest.postForEntity("/api/auth/reset-password",
                Map.of("token", token, "newPassword", NEW_PASSWORD), Map.class).getStatusCode())
                .isEqualTo(HttpStatus.OK);
        ResponseEntity<Map> session = login("late.account@example.test", NEW_PASSWORD);
        assertThat(session.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(rest.exchange("/api/leaves/my", HttpMethod.GET,
                new HttpEntity<>(bearer((String) session.getBody().get("token"))), Map.class)
                .getStatusCode()).isEqualTo(HttpStatus.OK);
    }

    @Test
    void anAdminCannotCreateAnAccountWithTheirOwnRoleOrAbove() {
        String adminToken = (String) login(ADMIN, ADMIN_PASSWORD).getBody().get("token");

        ResponseEntity<Map> response = rest.exchange("/api/employees/onboard", HttpMethod.POST,
                new HttpEntity<>(Map.of(
                        "name", "Too High", "email", "too.high@example.test",
                        "createAccount", true, "role", "ADMIN"), bearer(adminToken)), Map.class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
        assertThat(userRepository.existsByEmail("too.high@example.test")).isFalse();
    }
}
