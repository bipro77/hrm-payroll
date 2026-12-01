package com.hrm.payroll.service;

import com.hrm.payroll.dto.AuditLogResponse;
import com.hrm.payroll.entity.AuditLog;
import com.hrm.payroll.enums.AuditAction;
import com.hrm.payroll.repository.AuditLogRepository;
import com.hrm.payroll.service.impl.AuditServiceImpl;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.AuthorityUtils;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.transaction.PlatformTransactionManager;

import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class AuditServiceImplTest {

    private final AuditLogRepository repository = mock(AuditLogRepository.class);
    private final PlatformTransactionManager transactionManager = mock(PlatformTransactionManager.class);

    private AuditServiceImpl service;

    @BeforeEach
    void setUp() {
        service = new AuditServiceImpl(repository, transactionManager);
    }

    @AfterEach
    void clearSecurityContext() {
        SecurityContextHolder.clearContext();
    }

    private AuditLog savedEntry() {
        ArgumentCaptor<AuditLog> captor = ArgumentCaptor.forClass(AuditLog.class);
        verify(repository).save(captor.capture());
        return captor.getValue();
    }

    @Test
    void recordUsesTheAuthenticatedUserAsActor() {
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken("admin", null,
                        AuthorityUtils.createAuthorityList("ROLE_ADMIN")));

        service.record(AuditAction.PAYROLL_DELETED, "PAYROLL", "42", "employeeId=7");

        AuditLog entry = savedEntry();
        assertThat(entry.getActor()).isEqualTo("admin");
        assertThat(entry.getAction()).isEqualTo(AuditAction.PAYROLL_DELETED);
        assertThat(entry.getTargetType()).isEqualTo("PAYROLL");
        assertThat(entry.getTargetId()).isEqualTo("42");
        assertThat(entry.getDetails()).isEqualTo("employeeId=7");
        assertThat(entry.getOccurredAt()).isNotNull();
    }

    @Test
    void recordFallsBackToSystemWhenNobodyIsAuthenticated() {
        service.record(AuditAction.USER_REGISTERED, "USER", "1", null);

        assertThat(savedEntry().getActor()).isEqualTo("system");
    }

    @Test
    void recordTreatsAnAnonymousCallerAsSystem() {
        SecurityContextHolder.getContext().setAuthentication(
                new AnonymousAuthenticationToken("key", "anonymousUser",
                        AuthorityUtils.createAuthorityList("ROLE_ANONYMOUS")));

        service.record(AuditAction.USER_REGISTERED, "USER", "1", null);

        assertThat(savedEntry().getActor()).isEqualTo("system");
    }

    @Test
    void recordTruncatesValuesToTheColumnLengths() {
        String longText = "x".repeat(2000);

        service.record(AuditAction.PAYROLL_GENERATED, longText, longText, longText);

        AuditLog entry = savedEntry();
        assertThat(entry.getTargetType()).hasSize(40);
        assertThat(entry.getTargetId()).hasSize(64);
        assertThat(entry.getDetails()).hasSize(500);
    }

    @Test
    void recordPropagatesAFailureSoTheChangeFailsToo() {
        when(repository.save(any())).thenThrow(new IllegalStateException("db down"));

        assertThatThrownBy(() -> service.record(AuditAction.PAYROLL_DELETED, "PAYROLL", "1", null))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    void securityEventStoresTheGivenActor() {
        service.recordSecurityEvent(AuditAction.LOGIN_FAILED, "mallory", "USER", null,
                "reason=bad_credentials ip=10.0.0.1");

        AuditLog entry = savedEntry();
        assertThat(entry.getActor()).isEqualTo("mallory");
        assertThat(entry.getAction()).isEqualTo(AuditAction.LOGIN_FAILED);
        assertThat(entry.getDetails()).contains("bad_credentials");
    }

    @Test
    void securityEventUsesSystemForABlankActor() {
        service.recordSecurityEvent(AuditAction.LOGIN_FAILED, "  ", "USER", null, null);

        assertThat(savedEntry().getActor()).isEqualTo("system");
    }

    @Test
    void securityEventNeverThrowsWhenTheAuditWriteFails() {
        when(repository.save(any())).thenThrow(new IllegalStateException("db down"));

        assertThatCode(() -> service.recordSecurityEvent(
                AuditAction.LOGIN_FAILED, "mallory", "USER", null, null))
                .doesNotThrowAnyException();
    }

    @Test
    void readAuditUsesTheAuthenticatedUserAndTheirOwnTransaction() {
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken("hr.manager", null,
                        AuthorityUtils.createAuthorityList("ROLE_HR_MANAGER")));

        service.recordRead(AuditAction.PAYROLL_VIEWED, "PAYROLL", "42", "employeeId=7");

        AuditLog entry = savedEntry();
        assertThat(entry.getActor()).isEqualTo("hr.manager");
        assertThat(entry.getAction()).isEqualTo(AuditAction.PAYROLL_VIEWED);
        assertThat(entry.getTargetId()).isEqualTo("42");
        // Reads run in read-only transactions, so the entry must use a separate transaction.
        verify(transactionManager).getTransaction(
                org.mockito.ArgumentMatchers.argThat(def -> def.getPropagationBehavior()
                        == org.springframework.transaction.TransactionDefinition.PROPAGATION_REQUIRES_NEW));
    }

    @Test
    void readAuditNeverBreaksTheReadWhenTheAuditWriteFails() {
        when(repository.save(any())).thenThrow(new IllegalStateException("db down"));

        assertThatCode(() -> service.recordRead(AuditAction.EMPLOYEE_LIST_VIEWED, "EMPLOYEE", null, null))
                .doesNotThrowAnyException();
    }

    @Test
    @SuppressWarnings("unchecked")
    void searchMapsEntriesToResponses() {
        Instant now = Instant.now();
        AuditLog entry = AuditLog.builder()
                .id(5L).occurredAt(now).actor("admin").action(AuditAction.USER_ROLE_CHANGED)
                .targetType("USER").targetId("3").details("user=emp EMPLOYEE -> HR_MANAGER")
                .build();
        PageRequest pageable = PageRequest.of(0, 20);
        when(repository.findAll(any(Specification.class), any(PageRequest.class)))
                .thenReturn(new PageImpl<>(List.of(entry), pageable, 1));

        Page<AuditLogResponse> page = service.search(
                AuditAction.USER_ROLE_CHANGED, "Admin", now.minusSeconds(60), now.plusSeconds(60), pageable);

        assertThat(page.getTotalElements()).isEqualTo(1);
        AuditLogResponse response = page.getContent().get(0);
        assertThat(response.id()).isEqualTo(5L);
        assertThat(response.actor()).isEqualTo("admin");
        assertThat(response.action()).isEqualTo(AuditAction.USER_ROLE_CHANGED);
        assertThat(response.details()).contains("HR_MANAGER");
    }
}
