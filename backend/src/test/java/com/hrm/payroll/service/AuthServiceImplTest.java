package com.hrm.payroll.service;

import com.hrm.payroll.dto.AuthRequest;
import com.hrm.payroll.dto.AuthResponse;
import com.hrm.payroll.dto.RegisterRequest;
import com.hrm.payroll.entity.Role;
import com.hrm.payroll.entity.User;
import com.hrm.payroll.exception.AuthenticationFailedException;
import com.hrm.payroll.exception.DuplicateResourceException;
import com.hrm.payroll.repository.UserRepository;
import com.hrm.payroll.service.impl.AuthServiceImpl;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class AuthServiceImplTest {

    private final AuthenticationManager authenticationManager = mock(AuthenticationManager.class);
    private final JwtService jwtService = mock(JwtService.class);
    private final UserRepository userRepository = mock(UserRepository.class);
    private final PasswordEncoder passwordEncoder = mock(PasswordEncoder.class);

    private final AuthServiceImpl authService = new AuthServiceImpl(
            authenticationManager,
            jwtService,
            userRepository,
            passwordEncoder
    );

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
                .enabled(true)
                .build();

        when(userRepository.findByUsername("admin")).thenReturn(Optional.of(user));
        when(jwtService.generateToken("admin", "ADMIN")).thenReturn("jwt-token");
        when(jwtService.getExpirationSeconds()).thenReturn(36000L);

        AuthResponse response = authService.login(request);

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

        when(authenticationManager.authenticate(any(UsernamePasswordAuthenticationToken.class)))
                .thenThrow(new BadCredentialsException("Bad credentials"));

        assertThatThrownBy(() -> authService.login(request))
                .isInstanceOf(AuthenticationFailedException.class)
                .hasMessage("Invalid username or password");
    }

    @Test
    void registerRejectsDuplicateUsername() {
        RegisterRequest request = new RegisterRequest();
        request.setUsername("employee");
        request.setEmail("employee@example.com");
        request.setPassword("Password1!");
        request.setRole(Role.USER);

        when(userRepository.existsByUsername("employee")).thenReturn(true);

        assertThatThrownBy(() -> authService.register(request))
                .isInstanceOf(DuplicateResourceException.class)
                .hasMessage("Username already exists");
    }
}
