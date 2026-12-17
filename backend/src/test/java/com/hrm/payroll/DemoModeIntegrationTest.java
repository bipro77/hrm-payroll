package com.hrm.payroll;

import com.hrm.payroll.config.DemoDataSeeder;
import com.hrm.payroll.entity.Employee;
import com.hrm.payroll.entity.Payroll;
import com.hrm.payroll.enums.PayrollStatus;
import com.hrm.payroll.repository.EmployeeRepository;
import com.hrm.payroll.repository.PayrollRepository;
import com.hrm.payroll.service.EmailService;
import com.hrm.payroll.support.FullStackTestBase;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.openpdf.text.pdf.PdfReader;
import org.openpdf.text.pdf.parser.PdfTextExtractor;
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

import java.io.IOException;
import java.time.YearMonth;
import java.util.List;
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
    void anEditedEmailOfADemoAccountPersonIsPutBack() {
        Employee nadia = employeeRepository.findByEmail("nadia@demo.example.test").orElseThrow();
        nadia.setEmail("changed@elsewhere.test");
        employeeRepository.save(nadia);

        seeder.refresh();

        assertThat(employeeRepository.findById(nadia.getId()).orElseThrow().getEmail())
                .isEqualTo("nadia@demo.example.test");
        assertThat(payslipOf("nadia", YearMonth.now().minusMonths(1)).getStatus()).isEqualTo(PayrollStatus.PAID);
    }

    @Test
    void aDemoUserCanRead() {
        String hr = token(DemoDataSeeder.HR_USERNAME, PASSWORD);

        assertThat(call(HttpMethod.GET, "/api/employees", hr).getStatusCode()).isEqualTo(HttpStatus.OK);
    }

    @Test
    @SuppressWarnings("unchecked")
    void theDemoHasAnOrgChartWithOneTopPerson() {
        String hr = token(DemoDataSeeder.HR_USERNAME, PASSWORD);

        ResponseEntity<java.util.List> chart = rest.exchange("/api/org-chart", HttpMethod.GET,
                new HttpEntity<>(bearer(hr)), java.util.List.class);

        java.util.List<Map<String, Object>> nodes = chart.getBody();
        assertThat(nodes).hasSize(5);
        assertThat(nodes.stream().filter(n -> n.get("managerId") == null)).hasSize(1);
    }

    @Test
    void aDemoSetUpBeforeTheOrgChartExistedGetsOneAtTheNextTopUp() {
        java.util.List<Employee> staff = employeeRepository.findAll();
        staff.forEach(e -> e.setManager(null));
        employeeRepository.saveAll(staff);

        seeder.refresh();

        assertThat(employeeRepository.findOrgNodes().stream().filter(n -> n.managerId() == null)).hasSize(1);
    }

    @Test
    void anArrangementSomeoneChoseIsNotOverwritten() {
        Employee arif = employeeRepository.findByEmail("arif@demo.example.test").orElseThrow();
        Employee farzana = employeeRepository.findByEmail("farzana@demo.example.test").orElseThrow();
        farzana.setManager(arif);
        employeeRepository.save(farzana);

        seeder.refresh();

        assertThat(employeeRepository.findById(farzana.getId()).orElseThrow().getManager().getId())
                .isEqualTo(arif.getId());
    }

    @Test
    @SuppressWarnings("unchecked")
    void aDemoUserSeesNotificationsAndMayTickThemOff() {
        String hr = token(DemoDataSeeder.HR_USERNAME, PASSWORD);

        Map<String, Object> before = rest.exchange("/api/notifications", HttpMethod.GET,
                new HttpEntity<>(bearer(hr)), Map.class).getBody();
        assertThat(((Number) before.get("unread")).intValue()).isGreaterThanOrEqualTo(2);

        // Ticking off one's own notifications changes nothing others see, so a demo user may do it.
        assertThat(call(HttpMethod.POST, "/api/notifications/read", hr).getStatusCode())
                .isEqualTo(HttpStatus.NO_CONTENT);
    }

    private HttpHeaders bearer(String token) {
        HttpHeaders headers = new HttpHeaders();
        headers.setBearerAuth(token);
        return headers;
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

    private Payroll payslipOf(String mailbox, YearMonth month) {
        Long employeeId = employeeRepository.findByEmail(mailbox + "@demo.example.test").orElseThrow().getId();
        return payrollRepository
                .findByEmployee_IdAndMonthAndYear(employeeId, month.getMonthValue(), month.getYear())
                .orElseThrow();
    }

    private ResponseEntity<byte[]> pdf(Long payslipId, String token) {
        HttpHeaders headers = new HttpHeaders();
        if (token != null) {
            headers.setBearerAuth(token);
        }
        return rest.exchange("/api/payroll/" + payslipId + "/pdf", HttpMethod.GET,
                new HttpEntity<>(headers), byte[].class);
    }

    private static String textOf(byte[] document) throws IOException {
        try (PdfReader reader = new PdfReader(document)) {
            return new PdfTextExtractor(reader).getTextFromPage(1);
        }
    }

    @Test
    void anEmployeeDownloadsTheirPaidPayslip() throws IOException {
        Payroll own = payslipOf("arif", YearMonth.now().minusMonths(1));
        assertThat(own.getStatus()).isEqualTo(PayrollStatus.PAID);

        ResponseEntity<byte[]> response = pdf(own.getId(), token(DemoDataSeeder.EMPLOYEE_USERNAME, PASSWORD));

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(response.getHeaders().getContentType()).isEqualTo(MediaType.APPLICATION_PDF);
        assertThat(response.getHeaders().getContentDisposition().getFilename()).startsWith("payslip-");
        assertThat(textOf(response.getBody())).contains("Arif Hossain", "Net pay").doesNotContain("DRAFT");
    }

    @Test
    void aDraftIsKeptFromTheEmployeeButHrCanPreviewIt() throws IOException {
        Payroll draft = payslipOf("arif", YearMonth.now());
        String employee = token(DemoDataSeeder.EMPLOYEE_USERNAME, PASSWORD);

        assertThat(pdf(draft.getId(), employee).getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
        assertThat(call(HttpMethod.GET, "/api/payroll/" + draft.getId(), employee).getStatusCode())
                .isEqualTo(HttpStatus.CONFLICT);
        assertThat(call(HttpMethod.GET, "/api/payroll/my", employee).getBody().get("totalElements"))
                .isEqualTo(1);

        ResponseEntity<byte[]> preview = pdf(draft.getId(), token(DemoDataSeeder.HR_USERNAME, PASSWORD));
        assertThat(preview.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(textOf(preview.getBody())).contains("DRAFT");
    }

    @Test
    void aPayslipPdfIsRefusedToOthers() {
        Payroll someoneElses = payslipOf("nadia", YearMonth.now().minusMonths(1));
        String employee = token(DemoDataSeeder.EMPLOYEE_USERNAME, PASSWORD);

        assertThat(pdf(someoneElses.getId(), employee).getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
        assertThat(pdf(999_999L, employee).getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
        assertThat(pdf(someoneElses.getId(), null).getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
    }

    @Test
    void aDemoEmployeeCanHaveTheirPaidPayslipExplained() {
        String employee = token(DemoDataSeeder.EMPLOYEE_USERNAME, PASSWORD);
        Payroll own = payslipOf("arif", YearMonth.now().minusMonths(1));
        Payroll someoneElses = payslipOf("nadia", YearMonth.now().minusMonths(1));

        ResponseEntity<Map> response = call(HttpMethod.GET, "/api/payroll/" + own.getId() + "/explanation", employee);

        // AI is off here, so the application words it itself.
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(response.getBody().get("source")).isEqualTo("SUMMARY");
        assertThat((String) response.getBody().get("explanation")).contains("net pay");
        assertThat(call(HttpMethod.GET, "/api/payroll/" + someoneElses.getId() + "/explanation", employee)
                .getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
        assertThat(call(HttpMethod.GET,
                "/api/payroll/" + payslipOf("arif", YearMonth.now()).getId() + "/explanation", employee)
                .getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
    }

    @Test
    void aDemoUserMayUseChatSearchButNothingIsSentWithoutAi() {
        String employee = token(DemoDataSeeder.EMPLOYEE_USERNAME, PASSWORD);

        assertThat(call(HttpMethod.GET, "/api/chat", employee).getBody().get("available")).isEqualTo(false);
        // Past the read-only filter and on to validation: the empty body is what is refused.
        assertThat(call(HttpMethod.POST, "/api/chat", employee).getStatusCode())
                .isEqualTo(HttpStatus.BAD_REQUEST);
    }

    @Test
    void aDemoUserMayReadTheirProfileButNotChangeIt() {
        String employee = token(DemoDataSeeder.EMPLOYEE_USERNAME, PASSWORD);

        assertThat(call(HttpMethod.GET, "/api/profile", employee).getBody().get("username"))
                .isEqualTo(DemoDataSeeder.EMPLOYEE_USERNAME);
        assertThat(call(HttpMethod.PUT, "/api/profile/contact", employee).getStatusCode())
                .isEqualTo(HttpStatus.FORBIDDEN);
    }

    @Test
    void aDemoUserMayNotChangeThePicture() {
        String employee = token(DemoDataSeeder.EMPLOYEE_USERNAME, PASSWORD);

        assertThat(call(HttpMethod.DELETE, "/api/profile/photo", employee).getStatusCode())
                .isEqualTo(HttpStatus.FORBIDDEN);
        assertThat(call(HttpMethod.PUT, "/api/profile/photo", employee).getStatusCode())
                .isEqualTo(HttpStatus.FORBIDDEN);
    }

    @Test
    void onlyHrMayReviewDrafts() {
        String path = "/api/payroll/review?month=%d&year=%d"
                .formatted(YearMonth.now().getMonthValue(), YearMonth.now().getYear());

        assertThat(call(HttpMethod.GET, path, token(DemoDataSeeder.HR_USERNAME, PASSWORD)).getStatusCode())
                .isEqualTo(HttpStatus.OK);
        assertThat(call(HttpMethod.GET, path, token(DemoDataSeeder.EMPLOYEE_USERNAME, PASSWORD)).getStatusCode())
                .isEqualTo(HttpStatus.FORBIDDEN);
        assertThat(call(HttpMethod.GET, path.replace("review?", "review/summary?"),
                token(DemoDataSeeder.EMPLOYEE_USERNAME, PASSWORD)).getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
    }

    @Test
    void aDemoUserMayAskForALeaveDraftButNothingIsSavedOrSentWithoutAi() {
        String employee = token(DemoDataSeeder.EMPLOYEE_USERNAME, PASSWORD);

        assertThat(call(HttpMethod.GET, "/api/leaves/draft", employee).getBody().get("available")).isEqualTo(false);
        // Past the read-only filter and on to validation: the empty body is what is refused.
        assertThat(call(HttpMethod.POST, "/api/leaves/draft", employee).getStatusCode())
                .isEqualTo(HttpStatus.BAD_REQUEST);
    }

    @Test
    void theDashboardSummaryIsForHrOnly() {
        ResponseEntity<Map> summary = call(HttpMethod.GET, "/api/dashboard/summary",
                token(DemoDataSeeder.HR_USERNAME, PASSWORD));

        assertThat(summary.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat((List<?>) summary.getBody().get("attendance")).hasSize(7);
        assertThat((List<?>) summary.getBody().get("payroll")).hasSize(6);
        assertThat(call(HttpMethod.GET, "/api/dashboard/summary",
                token(DemoDataSeeder.EMPLOYEE_USERNAME, PASSWORD)).getStatusCode())
                .isEqualTo(HttpStatus.FORBIDDEN);
    }

    @Test
    void employeesCanBeSearched() {
        String hr = token(DemoDataSeeder.HR_USERNAME, PASSWORD);

        assertThat(call(HttpMethod.GET, "/api/employees?search=ARIF", hr).getBody().get("totalElements"))
                .isEqualTo(1);
        // A wildcard is text, not a pattern.
        assertThat(call(HttpMethod.GET, "/api/employees?search=%25", hr).getBody().get("totalElements"))
                .isEqualTo(0);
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
