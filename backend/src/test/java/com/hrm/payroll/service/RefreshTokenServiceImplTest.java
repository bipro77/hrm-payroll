package com.hrm.payroll.service;

import com.hrm.payroll.entity.RefreshToken;
import com.hrm.payroll.entity.User;
import com.hrm.payroll.enums.AuditAction;
import com.hrm.payroll.exception.AuthenticationFailedException;
import com.hrm.payroll.repository.RefreshTokenRepository;
import com.hrm.payroll.service.impl.AuthServiceImpl;
import com.hrm.payroll.service.impl.RefreshTokenServiceImpl;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.Arrays;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class RefreshTokenServiceImplTest {

    private final RefreshTokenRepository repository = mock(RefreshTokenRepository.class);
    private final AuditService auditService = mock(AuditService.class);

    private RefreshTokenServiceImpl service;
    private User user;

    @BeforeEach
    void setUp() {
        service = new RefreshTokenServiceImpl(repository, auditService);
        ReflectionTestUtils.setField(service, "refreshExpirationMs", 60_000L);
        user = User.builder().id(9L).username("alice").build();
        when(repository.save(any(RefreshToken.class))).thenAnswer(inv -> inv.getArgument(0));
    }

    private RefreshToken token(String value, boolean revoked, Instant expiresAt) {
        return RefreshToken.builder()
                .token(value).user(user).familyId("family-1")
                .expiresAt(expiresAt).revoked(revoked).build();
    }

    @Test
    void rotatingAValidTokenRevokesItAndIssuesOneInTheSameFamily() {
        RefreshToken current = token("old", false, Instant.now().plusSeconds(60));
        when(repository.findByToken("old")).thenReturn(Optional.of(current));

        RefreshToken rotated = service.rotate("old");

        assertThat(current.isRevoked()).isTrue();
        assertThat(rotated.isRevoked()).isFalse();
        assertThat(rotated.getToken()).isNotEqualTo("old");
        assertThat(rotated.getFamilyId()).isEqualTo("family-1");
        verify(repository, never()).revokeAllByFamilyId(any());
    }

    @Test
    void presentingAnAlreadyUsedTokenRevokesTheWholeFamilyAndIsAudited() {
        when(repository.findByToken("stolen"))
                .thenReturn(Optional.of(token("stolen", true, Instant.now().plusSeconds(60))));

        assertThatThrownBy(() -> service.rotate("stolen"))
                .isInstanceOf(AuthenticationFailedException.class)
                .hasMessageContaining("reuse detected");

        verify(repository).revokeAllByFamilyId("family-1");
        verify(auditService).recordSecurityEvent(
                eq(AuditAction.REFRESH_TOKEN_REUSE_DETECTED), eq("alice"), eq("USER"), eq("9"), any());
    }

    @Test
    void anExpiredTokenIsRejectedWithoutRevokingTheFamily() {
        when(repository.findByToken("expired"))
                .thenReturn(Optional.of(token("expired", false, Instant.now().minusSeconds(1))));

        assertThatThrownBy(() -> service.rotate("expired"))
                .isInstanceOf(AuthenticationFailedException.class)
                .hasMessageContaining("expired");

        verify(repository, never()).revokeAllByFamilyId(any());
    }

    @Test
    void anUnknownTokenIsRejected() {
        when(repository.findByToken("nope")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.rotate("nope"))
                .isInstanceOf(AuthenticationFailedException.class);
    }

    /**
     * Unit tests with mocks cannot observe a transaction rollback, so this pins the
     * configuration that makes the family revocation survive the exception it throws.
     * Removing noRollbackFor silently turns reuse detection into a no-op.
     */
    @Test
    void reuseDetectionIsNotRolledBackByTheExceptionItThrows() throws NoSuchMethodException {
        Transactional onRotate = RefreshTokenServiceImpl.class
                .getMethod("rotate", String.class).getAnnotation(Transactional.class);
        Transactional onRefresh = Arrays.stream(AuthServiceImpl.class.getMethods())
                .filter(m -> m.getName().equals("refresh"))
                .findFirst().orElseThrow().getAnnotation(Transactional.class);

        assertThat(onRotate.noRollbackFor()).contains(AuthenticationFailedException.class);
        assertThat(onRefresh.noRollbackFor()).contains(AuthenticationFailedException.class);
    }
}
