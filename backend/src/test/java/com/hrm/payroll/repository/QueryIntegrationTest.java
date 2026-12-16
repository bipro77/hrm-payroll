package com.hrm.payroll.repository;

import com.hrm.payroll.dto.AuditLogResponse;
import com.hrm.payroll.entity.Attendance;
import com.hrm.payroll.entity.AuditLog;
import com.hrm.payroll.entity.Employee;
import com.hrm.payroll.entity.RefreshToken;
import com.hrm.payroll.entity.Role;
import com.hrm.payroll.entity.User;
import com.hrm.payroll.enums.AttendanceStatus;
import com.hrm.payroll.enums.AuditAction;
import com.hrm.payroll.service.AuditService;
import com.hrm.payroll.service.impl.AuditServiceImpl;
import com.hrm.payroll.support.PostgresTestBase;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Runs the repository queries against real PostgreSQL. Several of these cannot be tested
 * on an in-memory database: PostgreSQL is stricter about untyped parameters, which is how a
 * date-filtered attendance query once failed with HTTP 500 in production-like conditions.
 *
 * Each test runs in a transaction that is rolled back, so tests do not affect each other.
 */
@DataJpaTest(properties = PostgresTestBase.NO_ENV_FILE)
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Import(AuditServiceImpl.class)
class QueryIntegrationTest extends PostgresTestBase {

    private static final Pageable FIRST_PAGE = PageRequest.of(0, 20);

    @Autowired private EmployeeRepository employeeRepository;
    @Autowired private AttendanceRepository attendanceRepository;
    @Autowired private UserRepository userRepository;
    @Autowired private RefreshTokenRepository refreshTokenRepository;
    @Autowired private AuditLogRepository auditLogRepository;
    @Autowired private AuditService auditService;
    @Autowired private EntityManager entityManager;

    // ── Attendance filters (regression: null filter parameters) ──────────────

    private Employee employeeWithThreeDays(LocalDate firstDay) {
        Employee employee = employeeRepository.save(Employee.builder()
                .name("Query Test").email("query.test@example.test")
                .department("QA").designation("Tester").salary(new BigDecimal("1000")).build());
        attendanceRepository.save(Attendance.builder().employee(employee)
                .attendanceDate(firstDay).status(AttendanceStatus.PRESENT).build());
        attendanceRepository.save(Attendance.builder().employee(employee)
                .attendanceDate(firstDay.plusDays(1)).status(AttendanceStatus.HALF_DAY).build());
        attendanceRepository.save(Attendance.builder().employee(employee)
                .attendanceDate(firstDay.plusDays(2)).status(AttendanceStatus.ABSENT).build());
        attendanceRepository.flush();
        return employee;
    }

    private long countAttendance(Long employeeId, LocalDate from, LocalDate to, AttendanceStatus status) {
        return attendanceRepository
                .findByEmployeeIdWithFilters(employeeId, from, to, status, FIRST_PAGE)
                .getTotalElements();
    }

    @Test
    void attendanceFiltersWorkForEveryCombinationOfNullAndNonNullParameters() {
        LocalDate day1 = LocalDate.of(2026, 11, 2);
        Long id = employeeWithThreeDays(day1).getId();

        assertThat(countAttendance(id, null, null, null)).as("no filters").isEqualTo(3);
        assertThat(countAttendance(id, day1, null, null)).as("from only").isEqualTo(3);
        assertThat(countAttendance(id, day1.plusDays(1), null, null)).as("from later").isEqualTo(2);
        assertThat(countAttendance(id, null, day1.plusDays(1), null)).as("to only").isEqualTo(2);
        assertThat(countAttendance(id, day1, day1, null)).as("single day").isEqualTo(1);
        assertThat(countAttendance(id, null, null, AttendanceStatus.PRESENT)).as("status only").isEqualTo(1);
        assertThat(countAttendance(id, day1, day1.plusDays(2), AttendanceStatus.HALF_DAY))
                .as("range and status").isEqualTo(1);
        assertThat(countAttendance(id, day1.plusDays(3), null, null)).as("after all records").isZero();
        assertThat(countAttendance(id, day1, day1, AttendanceStatus.ABSENT))
                .as("range and non-matching status").isZero();
    }

    // ── Audit trail search ───────────────────────────────────────────────────

    private void audit(String actor, AuditAction action, Instant at) {
        auditLogRepository.saveAndFlush(AuditLog.builder()
                .occurredAt(at).actor(actor).action(action)
                .targetType("USER").targetId("1").details("integration test").build());
    }

    @Test
    void auditSearchFiltersByActionActorAndTimeWindowAndSortsNewestFirst() {
        Instant base = Instant.parse("2030-01-01T00:00:00Z");
        audit("audit-query-actor", AuditAction.LOGIN_FAILED, base);
        audit("audit-query-actor", AuditAction.PASSWORD_CHANGED, base.plusSeconds(3600));
        audit("someone-else", AuditAction.LOGIN_FAILED, base.plusSeconds(7200));

        Pageable newestFirst = PageRequest.of(0, 20,
                org.springframework.data.domain.Sort.by(
                        org.springframework.data.domain.Sort.Order.desc("occurredAt")));

        Page<AuditLogResponse> byActionAndActor = auditService.search(
                AuditAction.LOGIN_FAILED, "AUDIT-QUERY-ACTOR", null, null, newestFirst);
        assertThat(byActionAndActor.getContent()).hasSize(1);
        assertThat(byActionAndActor.getContent().get(0).occurredAt()).isEqualTo(base);

        Page<AuditLogResponse> byWindow = auditService.search(
                null, null, base.plusSeconds(1800), base.plusSeconds(7300), newestFirst);
        assertThat(byWindow.getContent()).extracting(AuditLogResponse::actor)
                .containsExactly("someone-else", "audit-query-actor");

        Page<AuditLogResponse> byActorOnly = auditService.search(
                null, "audit-query-actor", base.minusSeconds(1), base.plusSeconds(9000), newestFirst);
        assertThat(byActorOnly.getContent()).extracting(AuditLogResponse::action)
                .containsExactly(AuditAction.PASSWORD_CHANGED, AuditAction.LOGIN_FAILED);
    }

    // ── Refresh-token family revocation ──────────────────────────────────────

    private RefreshToken token(User user, String family) {
        return refreshTokenRepository.save(RefreshToken.builder()
                .token(UUID.randomUUID().toString()).user(user).familyId(family)
                .expiresAt(Instant.now().plusSeconds(600)).revoked(false).build());
    }

    @Test
    void revokingAFamilyRevokesEveryTokenInItAndNoOthers() {
        User user = userRepository.save(User.builder()
                .username("rt.user").email("rt.user@example.test").password("not-a-real-hash")
                .role(Role.EMPLOYEE).active(true).build());
        RefreshToken a = token(user, "family-a");
        RefreshToken b = token(user, "family-a");
        RefreshToken other = token(user, "family-b");
        entityManager.flush();

        refreshTokenRepository.revokeAllByFamilyId("family-a");
        entityManager.clear(); // the bulk update bypasses the persistence context

        assertThat(refreshTokenRepository.findByToken(a.getToken()).orElseThrow().isRevoked()).isTrue();
        assertThat(refreshTokenRepository.findByToken(b.getToken()).orElseThrow().isRevoked()).isTrue();
        assertThat(refreshTokenRepository.findByToken(other.getToken()).orElseThrow().isRevoked()).isFalse();
    }
}
