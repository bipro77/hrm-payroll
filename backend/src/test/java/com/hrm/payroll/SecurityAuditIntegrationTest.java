package com.hrm.payroll;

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

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * End-to-end checks through the real HTTP stack, security filter chain, PostgreSQL and Redis.
 * Covers behaviour that unit tests with mocks cannot see: transactions, rollbacks and the
 * order of filters.
 */
@AutoConfigureTestRestTemplate
@SpringBootTest(
        webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = FullStackTestBase.NO_ENV_FILE)
class SecurityAuditIntegrationTest extends FullStackTestBase {

    private static final String SUPER_ADMIN = "test.superadmin";
    private static final String SUPER_ADMIN_PASSWORD = "Super#Test1Pass";
    private static final String ADMIN = "test.admin";
    private static final String ADMIN_PASSWORD = "Admin#Test1Pass";

    @Autowired
    private TestRestTemplate rest;

    // ── helpers ──────────────────────────────────────────────────────────────

    private ResponseEntity<Map> postLogin(String username, String password) {
        return rest.postForEntity("/api/auth/login",
                Map.of("username", username, "password", password), Map.class);
    }

    private String accessToken(String username, String password) {
        ResponseEntity<Map> response = postLogin(username, password);
        assertThat(response.getStatusCode()).as("login as " + username).isEqualTo(HttpStatus.OK);
        return (String) response.getBody().get("token");
    }

    private HttpHeaders bearer(String token) {
        HttpHeaders headers = new HttpHeaders();
        headers.setBearerAuth(token);
        headers.setContentType(MediaType.APPLICATION_JSON);
        return headers;
    }

    private ResponseEntity<Map> get(String path, String tokenOrNull) {
        HttpHeaders headers = tokenOrNull == null ? new HttpHeaders() : bearer(tokenOrNull);
        return rest.exchange(path, HttpMethod.GET, new HttpEntity<>(headers), Map.class);
    }

    private static String cookieFrom(ResponseEntity<?> response) {
        String setCookie = response.getHeaders().getFirst(HttpHeaders.SET_COOKIE);
        assertThat(setCookie).as("Set-Cookie header").isNotNull();
        return setCookie.split(";", 2)[0];
    }

    private ResponseEntity<Map> refresh(String cookie) {
        HttpHeaders headers = new HttpHeaders();
        headers.add(HttpHeaders.COOKIE, cookie);
        return rest.exchange("/api/auth/refresh", HttpMethod.POST, new HttpEntity<>(headers), Map.class);
    }

    @SuppressWarnings("unchecked")
    private List<Map<String, Object>> auditEntries(String superAdminToken, String query) {
        ResponseEntity<Map> response = get("/api/admin/audit-logs?" + query, superAdminToken);
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        return (List<Map<String, Object>>) response.getBody().get("content");
    }

    // ── tests ────────────────────────────────────────────────────────────────

    @Test
    void onlySuperAdminCanReadTheAuditTrail() {
        String superAdminToken = accessToken(SUPER_ADMIN, SUPER_ADMIN_PASSWORD);
        String adminToken = accessToken(ADMIN, ADMIN_PASSWORD);

        assertThat(get("/api/admin/audit-logs", null).getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
        assertThat(get("/api/admin/audit-logs", adminToken).getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
        assertThat(get("/api/admin/audit-logs", superAdminToken).getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(get("/api/admin/audit-logs?action=NOT_AN_ACTION", superAdminToken).getStatusCode())
                .isEqualTo(HttpStatus.BAD_REQUEST);
    }

    @Test
    void aFailedLoginIsAuditedEvenThoughTheRequestFails() {
        String superAdminToken = accessToken(SUPER_ADMIN, SUPER_ADMIN_PASSWORD);

        ResponseEntity<Map> failed = postLogin("nobody.here", "Wrong#Pass1");
        assertThat(failed.getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);

        List<Map<String, Object>> entries =
                auditEntries(superAdminToken, "action=LOGIN_FAILED&actor=nobody.here");
        assertThat(entries).isNotEmpty();
        assertThat((String) entries.get(0).get("details")).contains("bad_credentials");
    }

    @Test
    void reusingARefreshTokenRevokesTheWholeFamilyAndIsAudited() {
        String superAdminToken = accessToken(SUPER_ADMIN, SUPER_ADMIN_PASSWORD);

        ResponseEntity<Map> login = postLogin(ADMIN, ADMIN_PASSWORD);
        String original = cookieFrom(login);

        ResponseEntity<Map> firstRefresh = refresh(original);
        assertThat(firstRefresh.getStatusCode()).isEqualTo(HttpStatus.OK);
        String newer = cookieFrom(firstRefresh);

        // Presenting the already-used token again is treated as theft...
        assertThat(refresh(original).getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
        // ...and the replacement issued from it must stop working too (the family is revoked).
        assertThat(refresh(newer).getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);

        assertThat(auditEntries(superAdminToken, "action=REFRESH_TOKEN_REUSE_DETECTED&actor=" + ADMIN))
                .isNotEmpty();
    }

    @Test
    void changePasswordWorksAndIsAudited() {
        String superAdminToken = accessToken(SUPER_ADMIN, SUPER_ADMIN_PASSWORD);

        // A dedicated user, so other tests keep their known passwords.
        ResponseEntity<Map> registered = rest.exchange("/api/auth/register", HttpMethod.POST,
                new HttpEntity<>(Map.of(
                        "username", "pw.change.user", "email", "pw.change@example.test",
                        "password", "Initial#Pass1", "role", "EMPLOYEE"), bearer(superAdminToken)),
                Map.class);
        assertThat(registered.getStatusCode()).isEqualTo(HttpStatus.CREATED);

        String userToken = accessToken("pw.change.user", "Initial#Pass1");
        ResponseEntity<Map> changed = rest.exchange("/api/auth/change-password", HttpMethod.POST,
                new HttpEntity<>(Map.of(
                        "currentPassword", "Initial#Pass1",
                        "newPassword", "Changed#Pass2", "confirmPassword", "Changed#Pass2"),
                        bearer(userToken)),
                Map.class);

        // Regression: this endpoint used to return 500 because it read a null UserDetails.
        assertThat(changed.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(postLogin("pw.change.user", "Initial#Pass1").getStatusCode())
                .isEqualTo(HttpStatus.UNAUTHORIZED);
        assertThat(postLogin("pw.change.user", "Changed#Pass2").getStatusCode()).isEqualTo(HttpStatus.OK);

        assertThat(auditEntries(superAdminToken, "action=PASSWORD_CHANGED&actor=pw.change.user")).isNotEmpty();
        assertThat(auditEntries(superAdminToken, "action=USER_REGISTERED&actor=" + SUPER_ADMIN)).isNotEmpty();
    }

    @Test
    void privilegedReadsOfEmployeeAndPayrollDataAreAudited() {
        String superAdminToken = accessToken(SUPER_ADMIN, SUPER_ADMIN_PASSWORD);
        String adminToken = accessToken(ADMIN, ADMIN_PASSWORD);

        assertThat(get("/api/employees", adminToken).getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(get("/api/payroll", adminToken).getStatusCode()).isEqualTo(HttpStatus.OK);

        // Reads write their audit entry in their own transaction, so it is visible straight away.
        assertThat(auditEntries(superAdminToken, "action=EMPLOYEE_LIST_VIEWED&actor=" + ADMIN)).isNotEmpty();
        assertThat(auditEntries(superAdminToken, "action=PAYROLL_LIST_VIEWED&actor=" + ADMIN)).isNotEmpty();

        // Opening the audit trail is itself recorded.
        auditEntries(superAdminToken, "size=1");
        assertThat(auditEntries(superAdminToken, "action=AUDIT_LOG_VIEWED&actor=" + SUPER_ADMIN)).isNotEmpty();
    }

    @Test
    void routingMistakesReturnClientErrorsNotServerErrors() {
        String adminToken = accessToken(ADMIN, ADMIN_PASSWORD);

        ResponseEntity<Map> wrongMethod = rest.exchange("/api/payroll", HttpMethod.POST,
                new HttpEntity<>(Map.of(), bearer(adminToken)), Map.class);
        assertThat(wrongMethod.getStatusCode()).isEqualTo(HttpStatus.METHOD_NOT_ALLOWED);

        ResponseEntity<Map> unknownPath = get("/api/does-not-exist", adminToken);
        assertThat(unknownPath.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
    }
}
