package com.hrm.payroll;

import com.hrm.payroll.repository.PasswordResetTokenRepository;
import com.hrm.payroll.repository.UserRepository;
import com.hrm.payroll.service.EmailService;
import com.hrm.payroll.support.FullStackTestBase;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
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

    private static final String TEMP_PASSWORD = "Temp#Pass1";

    @Test
    void anEmployeeCreatedByHrMustReplaceTheTemporaryPasswordBeforeUsingTheirAccount() {
        String adminToken = (String) login(ADMIN, ADMIN_PASSWORD).getBody().get("token");

        // 1. HR adds the employee with a login account and a temporary password. No email is involved.
        ResponseEntity<Map> created = rest.exchange("/api/employees/onboard", HttpMethod.POST,
                new HttpEntity<>(Map.of(
                        "name", "Journey Test", "email", "Journey.Test@example.test",
                        "department", "QA", "designation", "Tester", "salary", 40000,
                        "createAccount", true, "temporaryPassword", TEMP_PASSWORD), bearer(adminToken)), Map.class);
        assertThat(created.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        assertThat(created.getBody().get("username")).isEqualTo("journey.test@example.test");
        assertThat(created.getBody().get("invitationSent")).isEqualTo(false);
        var journeyUser = userRepository.findByUsername("journey.test@example.test").orElseThrow();
        assertThat(tokenRepository.findAll()).as("no invitation link is issued")
                .noneMatch(t -> t.getUser().getId().equals(journeyUser.getId()));

        // 2. A wrong password still fails; the temporary one signs in and says it must be replaced.
        assertThat(login("journey.test@example.test", NEW_PASSWORD).getStatusCode())
                .isEqualTo(HttpStatus.UNAUTHORIZED);
        ResponseEntity<Map> first = login("journey.test@example.test", TEMP_PASSWORD);
        assertThat(first.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(first.getBody().get("mustChangePassword")).isEqualTo(true);
        String firstToken = (String) first.getBody().get("token");

        // 3. Until then the server refuses everything else, even with a valid token.
        ResponseEntity<Map> blocked = rest.exchange("/api/leaves/my", HttpMethod.GET,
                new HttpEntity<>(bearer(firstToken)), Map.class);
        assertThat(blocked.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
        assertThat(blocked.getBody().get("error")).isEqualTo("PASSWORD_CHANGE_REQUIRED");

        // 4. Replacing the password lifts the restriction.
        ResponseEntity<Map> changed = rest.exchange("/api/auth/change-password", HttpMethod.POST,
                new HttpEntity<>(Map.of("currentPassword", TEMP_PASSWORD, "newPassword", NEW_PASSWORD,
                        "confirmPassword", NEW_PASSWORD), bearer(firstToken)), Map.class);
        assertThat(changed.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(login("journey.test@example.test", TEMP_PASSWORD).getStatusCode())
                .isEqualTo(HttpStatus.UNAUTHORIZED);

        ResponseEntity<Map> session = login("journey.test@example.test", NEW_PASSWORD);
        assertThat(session.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(session.getBody().get("mustChangePassword")).isEqualTo(false);
        ResponseEntity<Map> myLeaves = rest.exchange("/api/leaves/my", HttpMethod.GET,
                new HttpEntity<>(bearer((String) session.getBody().get("token"))), Map.class);
        assertThat(myLeaves.getStatusCode()).as("not 'not linked to an employee profile'")
                .isEqualTo(HttpStatus.OK);
    }

    @Test
    void anAccountCannotBeCreatedWithoutAPasswordOrWithAWeakOne() {
        String adminToken = (String) login(ADMIN, ADMIN_PASSWORD).getBody().get("token");

        ResponseEntity<Map> missing = rest.exchange("/api/employees/onboard", HttpMethod.POST,
                new HttpEntity<>(Map.of("name", "No Password", "email", "no.password@example.test",
                        "createAccount", true), bearer(adminToken)), Map.class);
        assertThat(missing.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);

        ResponseEntity<Map> weak = rest.exchange("/api/employees/onboard", HttpMethod.POST,
                new HttpEntity<>(Map.of("name", "Weak Password", "email", "weak.password@example.test",
                        "createAccount", true, "temporaryPassword", "password"), bearer(adminToken)), Map.class);
        assertThat(weak.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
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
                new HttpEntity<>(Map.of("temporaryPassword", TEMP_PASSWORD), bearer(adminToken)), Map.class);
        assertThat(account.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        assertThat(account.getBody().get("username")).isEqualTo("late.account@example.test");

        // A second attempt is refused.
        ResponseEntity<Map> again = rest.exchange("/api/employees/" + id + "/account", HttpMethod.POST,
                new HttpEntity<>(Map.of("temporaryPassword", TEMP_PASSWORD), bearer(adminToken)), Map.class);
        assertThat(again.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);

        // The employee signs in with the temporary password, replaces it, and then uses the app.
        ResponseEntity<Map> first = login("late.account@example.test", TEMP_PASSWORD);
        assertThat(first.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(rest.exchange("/api/auth/change-password", HttpMethod.POST,
                new HttpEntity<>(Map.of("currentPassword", TEMP_PASSWORD, "newPassword", NEW_PASSWORD,
                        "confirmPassword", NEW_PASSWORD), bearer((String) first.getBody().get("token"))), Map.class)
                .getStatusCode()).isEqualTo(HttpStatus.OK);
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
                        "createAccount", true, "role", "ADMIN", "temporaryPassword", TEMP_PASSWORD), bearer(adminToken)), Map.class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
        assertThat(userRepository.existsByEmail("too.high@example.test")).isFalse();
    }
}
