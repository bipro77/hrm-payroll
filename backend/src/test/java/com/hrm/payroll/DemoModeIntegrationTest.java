package com.hrm.payroll;

import com.hrm.payroll.config.DemoDataSeeder;
import com.hrm.payroll.repository.EmployeeRepository;
import com.hrm.payroll.repository.PayrollRepository;
import com.hrm.payroll.service.EmailService;
import com.hrm.payroll.support.FullStackTestBase;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verifyNoInteractions;

/** The public demo against real PostgreSQL and Redis: seeded data, and accounts that cannot write. */
@ActiveProfiles("demo")
@SpringBootTest(
        webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {FullStackTestBase.NO_ENV_FILE, "demo.password=Demo#Visitor1"})
class DemoModeIntegrationTest extends FullStackTestBase {

    private static final String PASSWORD = "Demo#Visitor1";

    @Autowired private TestRestTemplate rest;
    @Autowired private EmployeeRepository employeeRepository;
    @Autowired private PayrollRepository payrollRepository;
    @Autowired private DemoDataSeeder seeder;

    @MockitoBean private EmailService emailService;

    private String token(String username, String password) {
        ResponseEntity<Map> response = rest.postForEntity("/api/auth/login",
                Map.of("username", username, "password", password), Map.class);
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        return (String) response.getBody().get("token");
    }

    private ResponseEntity<Map> call(HttpMethod method, String path, String token) {
        HttpHeaders headers = new HttpHeaders();
        headers.setBearerAuth(token);
        headers.setContentType(MediaType.APPLICATION_JSON);
        return rest.exchange(path, method, new HttpEntity<>("{}", headers), Map.class);
    }

    @Test
    void theDemoIsSeededOnceWithPeopleAndPayslips() {
        long employees = employeeRepository.count();
        long payslips = payrollRepository.count();
        assertThat(employees).isEqualTo(5);
        assertThat(payslips).isEqualTo(10); // last month and this month

        seeder.run();

        assertThat(employeeRepository.count()).isEqualTo(employees);
        assertThat(payrollRepository.count()).isEqualTo(payslips);
    }

    @Test
    void aDemoUserCanRead() {
        String hr = token(DemoDataSeeder.HR_USERNAME, PASSWORD);

        assertThat(call(HttpMethod.GET, "/api/employees", hr).getStatusCode()).isEqualTo(HttpStatus.OK);
    }

    @ParameterizedTest
    @CsvSource({
            "demo.hr,       POST,   /api/employees/onboard",
            "demo.hr,       PUT,    /api/employees/1",
            "demo.hr,       DELETE, /api/employees/1",
            "demo.hr,       POST,   /api/payroll/generate/bulk",
            "demo.hr,       PATCH,  /api/payroll/1/status",
            "demo.hr,       PUT,    /api/leaves/1/approve",
            "demo.hr,       POST,   /api/auth/change-password",
            "demo.employee, POST,   /api/attendance/check-in",
            "demo.employee, POST,   /api/leaves",

    })
    void aDemoUserCannotChangeAnything(String username, String method, String path) {
        String demo = token(username, PASSWORD);

        ResponseEntity<Map> response = call(HttpMethod.valueOf(method), path, demo);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
        assertThat(response.getBody().get("message"))
                .isEqualTo("This is a read-only demo account. Changes are disabled.");
        assertThat(employeeRepository.count()).isEqualTo(5);
    }

    @Test
    void aDemoUserCanStillSignOut() {
        String hr = token(DemoDataSeeder.HR_USERNAME, PASSWORD);

        assertThat(call(HttpMethod.POST, "/api/auth/logout", hr).getStatusCode().is2xxSuccessful()).isTrue();
    }

    @Test
    void forgotPasswordSendsNothingForADemoAccount() {
        ResponseEntity<Map> response = rest.postForEntity("/api/auth/forgot-password",
                Map.of("email", "demo.hr@demo.example.test"), Map.class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        verifyNoInteractions(emailService);
    }

    @Test
    void otherAccountsAreNotAffected() {
        String admin = token("test.admin", "Admin#Test1Pass");

        // An empty body is rejected by validation, which shows the request got past the demo filter.
        assertThat(call(HttpMethod.POST, "/api/employees/onboard", admin).getStatusCode())
                .isEqualTo(HttpStatus.BAD_REQUEST);
    }
}
