package com.hrm.payroll;

import com.hrm.payroll.entity.Employee;
import com.hrm.payroll.entity.Role;
import com.hrm.payroll.entity.User;
import com.hrm.payroll.repository.EmployeeRepository;
import com.hrm.payroll.repository.UserRepository;
import com.hrm.payroll.service.EmailService;
import com.hrm.payroll.support.FullStackTestBase;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.*;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/** Notifications and the org chart through the real API and database. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = FullStackTestBase.NO_ENV_FILE)
class NotificationsAndOrgChartIntegrationTest extends FullStackTestBase {

    private static final String PASSWORD = "Notify#Test1";

    @Autowired private TestRestTemplate rest;
    @Autowired private UserRepository users;
    @Autowired private EmployeeRepository employees;
    @Autowired private PasswordEncoder encoder;

    @MockitoBean private EmailService emailService;

    private record Person(Long userId, Long employeeId, String token) {
    }

    private Person hr;
    private Person worker;

    @BeforeEach
    void people() {
        String run = UUID.randomUUID().toString().substring(0, 8);
        hr = person("hr-" + run, Role.HR_MANAGER);
        worker = person("worker-" + run, Role.EMPLOYEE);
    }

    private Person person(String name, Role role) {
        Employee employee = employees.save(Employee.builder().name(name).email(name + "@example.test")
                .department("Ops").designation("Staff").salary(new BigDecimal("12345.67"))
                .joiningDate(java.time.LocalDate.now().minusYears(1)).build());
        User user = users.save(User.builder().username(name).email(name + "@example.test")
                .password(encoder.encode(PASSWORD)).role(role).employee(employee).build());
        ResponseEntity<Map> login = rest.postForEntity("/api/auth/login",
                Map.of("username", name, "password", PASSWORD), Map.class);
        return new Person(user.getId(), employee.getId(), (String) login.getBody().get("token"));
    }

    private HttpEntity<Object> as(Person who, Object body) {
        HttpHeaders headers = new HttpHeaders();
        headers.setBearerAuth(who.token());
        headers.setContentType(MediaType.APPLICATION_JSON);
        return new HttpEntity<>(body, headers);
    }

    private Map<String, Object> notifications(Person who) {
        return rest.exchange("/api/notifications", HttpMethod.GET, as(who, null),
                new ParameterizedTypeReference<Map<String, Object>>() { }).getBody();
    }

    @SuppressWarnings("unchecked")
    private List<Map<String, Object>> items(Person who) {
        return (List<Map<String, Object>>) notifications(who).get("content");
    }

    private Number applyForLeave() {
        ResponseEntity<Map> response = rest.exchange("/api/leaves", HttpMethod.POST, as(worker, Map.of(
                "leaveType", "UNPAID", "startDate", "2031-03-03", "endDate", "2031-03-04",
                "reason", "Notification test")), Map.class);
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        return (Number) response.getBody().get("id");
    }

    @Test
    void aLeaveRequestReachesHrAndTheDecisionReachesTheApplicant() {
        Number leaveId = applyForLeave();

        assertThat(items(hr)).anySatisfy(n -> {
            assertThat(n.get("type")).isEqualTo("LEAVE_REQUESTED");
            assertThat(n.get("read")).isEqualTo(false);
        });
        assertThat(items(worker)).isEmpty();

        ResponseEntity<Map> approved = rest.exchange("/api/leaves/" + leaveId + "/approve", HttpMethod.PUT,
                as(hr, Map.of("remarks", "Enjoy")), Map.class);
        assertThat(approved.getStatusCode()).isEqualTo(HttpStatus.OK);

        assertThat(items(worker)).singleElement().satisfies(n -> {
            assertThat(n.get("type")).isEqualTo("LEAVE_APPROVED");
            assertThat(n.get("link")).isEqualTo("/my-leaves");
        });
        assertThat(notifications(worker).get("unread")).isEqualTo(1);
    }

    @Test
    void markingReadOnlyAffectsTheCallersOwnNotifications() {
        applyForLeave();
        Number hrNotification = (Number) items(hr).get(0).get("id");

        // The worker names HR's notification: nothing changes for HR.
        ResponseEntity<Void> attempt = rest.exchange("/api/notifications/read", HttpMethod.POST,
                as(worker, Map.of("ids", List.of(hrNotification))), Void.class);
        assertThat(attempt.getStatusCode()).isEqualTo(HttpStatus.NO_CONTENT);
        assertThat(items(hr).get(0).get("read")).isEqualTo(false);

        // HR marks it themselves, and the badge count follows.
        long unreadBefore = ((Number) notifications(hr).get("unread")).longValue();
        rest.exchange("/api/notifications/read", HttpMethod.POST,
                as(hr, Map.of("ids", List.of(hrNotification))), Void.class);
        assertThat(((Number) notifications(hr).get("unread")).longValue()).isEqualTo(unreadBefore - 1);

        // No body at all means "all of mine".
        rest.exchange("/api/notifications/read", HttpMethod.POST, as(hr, null), Void.class);
        assertThat(notifications(hr).get("unread")).isEqualTo(0);
    }

    @Test
    void notificationsRequireSigningIn() {
        assertThat(rest.getForEntity("/api/notifications", Map.class).getStatusCode())
                .isIn(HttpStatus.UNAUTHORIZED, HttpStatus.FORBIDDEN);
    }

    @Test
    @SuppressWarnings("unchecked")
    void theOrgChartShowsNamesAndTitlesButNothingPrivate() {
        ResponseEntity<List> chart = rest.exchange("/api/org-chart", HttpMethod.GET, as(worker, null), List.class);

        assertThat(chart.getStatusCode()).isEqualTo(HttpStatus.OK);
        List<Map<String, Object>> nodes = chart.getBody();
        assertThat(nodes).anySatisfy(n -> assertThat(n.get("id")).isEqualTo(hr.employeeId().intValue()));
        assertThat(nodes).allSatisfy(n -> assertThat(n.keySet())
                .containsExactlyInAnyOrder("id", "name", "designation", "department", "managerId"));
        assertThat(chart.getBody().toString()).doesNotContain("12345.67").doesNotContain("@example.test");
    }

    @Test
    void anEmployeeSignedOutCannotReadTheOrgChart() {
        assertThat(rest.getForEntity("/api/org-chart", String.class).getStatusCode())
                .isIn(HttpStatus.UNAUTHORIZED, HttpStatus.FORBIDDEN);
    }

    private ResponseEntity<Map> setManager(Person boss, Person report, Long managerId) {
        Map<String, Object> body = new java.util.HashMap<>();
        body.put("name", report.employeeId() + " renamed");
        body.put("email", "m" + report.employeeId() + "@example.test");
        body.put("salary", 1000);
        body.put("managerId", managerId);
        return rest.exchange("/api/employees/" + report.employeeId(), HttpMethod.PUT, as(boss, body), Map.class);
    }

    @Test
    void managersAreSetAndALoopIsRefused() {
        ResponseEntity<Map> set = setManager(hr, worker, hr.employeeId());
        assertThat(set.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(((Number) set.getBody().get("managerId")).longValue()).isEqualTo(hr.employeeId());

        // HR now reports to the person who reports to HR: a loop.
        ResponseEntity<Map> loop = setManager(hr, hr, worker.employeeId());
        assertThat(loop.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);

        // An employee cannot change who reports to whom.
        ResponseEntity<Map> notAllowed = setManager(worker, worker, null);
        assertThat(notAllowed.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
    }
}
