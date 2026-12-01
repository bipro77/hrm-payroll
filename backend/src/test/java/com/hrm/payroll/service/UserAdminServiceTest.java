package com.hrm.payroll.service;

import com.hrm.payroll.dto.UserAdminResponse;
import com.hrm.payroll.entity.Role;
import com.hrm.payroll.entity.User;
import com.hrm.payroll.enums.AuditAction;
import com.hrm.payroll.exception.ResourceNotFoundException;
import com.hrm.payroll.repository.UserRepository;
import com.hrm.payroll.service.impl.UserAdminService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.access.AccessDeniedException;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class UserAdminServiceTest {

    @Mock private UserRepository userRepository;
    @Mock private RefreshTokenService refreshTokenService;
    @Mock private AuditService auditService;

    private UserAdminService service;

    private User admin;
    private User hr;
    private User employee;

    @BeforeEach
    void setUp() {
        service = new UserAdminService(userRepository, refreshTokenService, auditService);
        admin = User.builder().id(1L).username("admin").email("a@x.com").role(Role.ADMIN).active(true).build();
        hr = User.builder().id(2L).username("hr").email("h@x.com").role(Role.HR_MANAGER).active(true).build();
        employee = User.builder().id(3L).username("emp").email("e@x.com").role(Role.EMPLOYEE).active(true).build();
        // Lenient: the HR-manager test acts as "hr", so this stub is not used there.
        lenient().when(userRepository.findByUsername("admin")).thenReturn(Optional.of(admin));
    }

    @Test
    void adminCanPromoteEmployeeToHrManagerAndSessionsAreRevoked() {
        when(userRepository.findById(3L)).thenReturn(Optional.of(employee));

        UserAdminResponse result = service.changeRole("admin", 3L, Role.HR_MANAGER);

        assertThat(result.role()).isEqualTo("HR_MANAGER");
        verify(userRepository).save(employee);
        verify(refreshTokenService).revokeAllForUser(employee);
        verify(auditService).record(eq(AuditAction.USER_ROLE_CHANGED), eq("USER"), eq("3"),
                contains("EMPLOYEE -> HR_MANAGER"));
    }

    @Test
    void adminCannotAssignAdminRole() {
        when(userRepository.findById(3L)).thenReturn(Optional.of(employee));

        assertThatThrownBy(() -> service.changeRole("admin", 3L, Role.ADMIN))
                .isInstanceOf(AccessDeniedException.class);
        verify(userRepository, never()).save(any());
        verifyNoInteractions(auditService);
    }

    @Test
    void adminCannotChangeOwnRole() {
        when(userRepository.findById(1L)).thenReturn(Optional.of(admin));

        assertThatThrownBy(() -> service.changeRole("admin", 1L, Role.EMPLOYEE))
                .isInstanceOf(AccessDeniedException.class);
    }

    @Test
    void hrManagerCannotManageAdmin() {
        when(userRepository.findByUsername("hr")).thenReturn(Optional.of(hr));
        when(userRepository.findById(1L)).thenReturn(Optional.of(admin));

        assertThatThrownBy(() -> service.setActive("hr", 1L, false))
                .isInstanceOf(AccessDeniedException.class);
    }

    @Test
    void deactivatingUserRevokesSessions() {
        when(userRepository.findById(2L)).thenReturn(Optional.of(hr));

        UserAdminResponse result = service.setActive("admin", 2L, false);

        assertThat(result.active()).isFalse();
        verify(refreshTokenService).revokeAllForUser(hr);
        verify(auditService).record(eq(AuditAction.USER_STATUS_CHANGED), eq("USER"), eq("2"),
                contains("active=false"));
    }

    @Test
    void reactivatingUserDoesNotRevokeSessions() {
        hr.setActive(false);
        when(userRepository.findById(2L)).thenReturn(Optional.of(hr));

        service.setActive("admin", 2L, true);

        assertThat(hr.isActive()).isTrue();
        verify(refreshTokenService, never()).revokeAllForUser(any());
    }

    @Test
    void unknownTargetIsNotFound() {
        when(userRepository.findById(99L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.setActive("admin", 99L, false))
                .isInstanceOf(ResourceNotFoundException.class);
    }
}
