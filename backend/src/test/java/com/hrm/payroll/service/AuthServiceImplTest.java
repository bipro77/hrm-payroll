package com.hrm.payroll.service;

import com.hrm.payroll.dto.AuthRequest;
import com.hrm.payroll.dto.AuthResponse;
import com.hrm.payroll.dto.RegisterRequest;
import com.hrm.payroll.entity.RefreshToken;
import com.hrm.payroll.entity.Role;
import com.hrm.payroll.service.RefreshTokenService;
import com.hrm.payroll.service.TokenBlacklistService;
import com.hrm.payroll.entity.User;
import com.hrm.payroll.enums.AuditAction;
import com.hrm.payroll.exception.AuthenticationFailedException;
import com.hrm.payroll.exception.DuplicateResourceException;
import com.hrm.payroll.repository.UserRepository;
import com.hrm.payroll.security.CookieHelper;
import com.hrm.payroll.exception.TooManyLoginAttemptsException;
import com.hrm.payroll.security.LoginRateLimiter;
import com.hrm.payroll.security.RoleSecurityService;
import com.hrm.payroll.service.impl.AuthServiceImpl;
import jakarta.servlet.http.HttpServletResponse;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class AuthServiceImplTest {

    private final AuthenticationManager authenticationManager = mock(AuthenticationManager.class);
    private final JwtService jwtService = mock(JwtService.class);
    private final RefreshTokenService refreshTokenService = mock(RefreshTokenService.class);
    private final TokenBlacklistService tokenBlacklistService = mock(TokenBlacklistService.class);
    private final UserRepository userRepository = mock(UserRepository.class);
    private final PasswordEncoder passwordEncoder = mock(PasswordEncoder.class);
    private final RoleSecurityService roleSecurityService = new RoleSecurityService();
    private final AuditService auditService = mock(AuditService.class);
    private final LoginRateLimiter rateLimiter = mock(LoginRateLimiter.class);
    private final CookieHelper cookieHelper = mock(CookieHelper.class);
    private final HttpServletResponse httpResponse = mock(HttpServletResponse.class);

    private final AuthServiceImpl authService = new AuthServiceImpl(
            authenticationManager,
            jwtService,
            refreshTokenService,
            tokenBlacklistService,
            userRepository,
            passwordEncoder,
            roleSecurityService,
            auditService,
            rateLimiter,
            cookieHelper
    );

    @AfterEach
    void clearSecurityContext() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void loginReturnsJwtForValidCredentials() {
        AuthRequest request = AuthRequest.builder()
                .username("admin")
                .password("admin")
                .build();
        User user = User.builder()
                .username("admin")
                .email("admin@gmail.com")
                .role(Role.ADMIN)
                .active(true)
                .build();

        when(rateLimiter.isAllowed(any())).thenReturn(true);
        when(userRepository.findByUsernameOrEmail("admin")).thenReturn(Optional.of(user));
        when(jwtService.generateToken("admin", "ADMIN")).thenReturn("jwt-token");
        when(jwtService.getExpirationSeconds()).thenReturn(36000L);
        when(refreshTokenService.create(user)).thenReturn(RefreshToken.builder().token("rt").build());

        AuthResponse response = authService.login(request, httpResponse);

        assertThat(response.getToken()).isEqualTo("jwt-token");
        assertThat(response.getTokenType()).isEqualTo("Bearer");
        assertThat(response.getUsername()).isEqualTo("admin");
        assertThat(response.getRole()).isEqualTo("ADMIN");
        verify(authenticationManager).authenticate(any(UsernamePasswordAuthenticationToken.class));
    }

    @Test
    void loginRejectsBadCredentials() {
        AuthRequest request = AuthRequest.builder()
                .username("admin")
                .password("wrong")
                .build();

        when(rateLimiter.isAllowed(any())).thenReturn(true);
        when(authenticationManager.authenticate(any(UsernamePasswordAuthenticationToken.class)))
                .thenThrow(new BadCredentialsException("Bad credentials"));

        assertThatThrownBy(() -> authService.login(request, httpResponse))
                .isInstanceOf(AuthenticationFailedException.class)
                .hasMessage("Invalid username or password");
        verify(auditService).recordSecurityEvent(
                eq(AuditAction.LOGIN_FAILED), eq("admin"), eq("USER"), isNull(), contains("bad_credentials"));
    }

    @Test
    void theFailureThatLocksTheAddressSaysHowLongToWait() {
        AuthRequest request = AuthRequest.builder()
                .username("admin")
                .password("wrong")
                .build();

        when(rateLimiter.isAllowed(any())).thenReturn(true);
        when(rateLimiter.lockoutSecondsRemaining(any())).thenReturn(900L);
        when(authenticationManager.authenticate(any(UsernamePasswordAuthenticationToken.class)))
                .thenThrow(new BadCredentialsException("Bad credentials"));

        assertThatThrownBy(() -> authService.login(request, httpResponse))
                .isInstanceOf(TooManyLoginAttemptsException.class);
        verify(rateLimiter).recordFailure(any());
    }

    @Test
    void loginIsAuditedWhenRateLimited() {
        AuthRequest request = AuthRequest.builder()
                .username("admin")
                .password("whatever")
                .build();

        when(rateLimiter.isAllowed(any())).thenReturn(false);
        when(rateLimiter.lockoutSecondsRemaining(any())).thenReturn(600L);

        assertThatThrownBy(() -> authService.login(request, httpResponse))
                .isInstanceOfSatisfying(TooManyLoginAttemptsException.class,
                        ex -> assertThat(ex.getRetryAfterSeconds()).isEqualTo(600));
        verify(auditService).recordSecurityEvent(
                eq(AuditAction.LOGIN_BLOCKED_RATE_LIMIT), eq("admin"), eq("USER"), isNull(), any());
        verify(authenticationManager, never()).authenticate(any());
    }

    @Test
    void registerRejectsDuplicateUsername() {
        RegisterRequest request = new RegisterRequest();
        request.setUsername("employee");
        request.setEmail("employee@example.com");
        request.setPassword("Password1!");
        request.setRole(Role.EMPLOYEE);

        when(userRepository.existsByUsername("employee")).thenReturn(true);

        assertThatThrownBy(() -> authService.register(request))
                .isInstanceOf(DuplicateResourceException.class)
                .hasMessage("Username already exists");
    }

    @Test
    void registerRejectsAdminCreationByAdmin() {
        RegisterRequest request = new RegisterRequest();
        request.setUsername("new-admin");
        request.setEmail("new-admin@example.com");
        request.setPassword("Password1!");
        request.setRole(Role.ADMIN);

        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(
                        "admin",
                        null,
                        List.of(new SimpleGrantedAuthority(Role.ADMIN.authority()))
                )
        );

        assertThatThrownBy(() -> authService.register(request))
                .isInstanceOf(AccessDeniedException.class)
                .hasMessage("Current user cannot create requested role: ADMIN");

    }
}
