package com.hrm.payroll.service.impl;

import com.hrm.payroll.dto.AuthRequest;
import com.hrm.payroll.dto.AuthResponse;
import com.hrm.payroll.dto.RegisterRequest;
import com.hrm.payroll.dto.RegisterResponse;
import com.hrm.payroll.entity.Role;
import com.hrm.payroll.entity.User;
import com.hrm.payroll.exception.AuthenticationFailedException;
import com.hrm.payroll.exception.DuplicateResourceException;
import com.hrm.payroll.repository.UserRepository;
import com.hrm.payroll.service.AuthService;
import com.hrm.payroll.service.JwtService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.DisabledException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Slf4j
public class AuthServiceImpl implements AuthService {

    private final AuthenticationManager authenticationManager;
    private final JwtService jwtService;
    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;

    @Override
    @Transactional(readOnly = true)
    public AuthResponse login(AuthRequest request) {
        String username = request.getUsername().trim();

        try {
            authenticationManager.authenticate(
                    new UsernamePasswordAuthenticationToken(username, request.getPassword())
            );
        } catch (DisabledException ex) {
            log.warn("Disabled account login attempt: {}", username);
            throw new AuthenticationFailedException("Account is disabled");
        } catch (BadCredentialsException ex) {
            log.warn("Invalid login attempt: {}", username);
            throw new AuthenticationFailedException("Invalid username or password");
        }

        User user = findByUsernameOrEmail(username)
                .orElseThrow(() -> new AuthenticationFailedException("Invalid username or password"));

        if (!user.isActive()) {
            throw new AuthenticationFailedException("Account is inactive");
        }

        String token = jwtService.generateToken(user.getUsername(), user.getRole().name());

        return new AuthResponse(
                token,
                "Bearer",
                jwtService.getExpirationSeconds(),
                user.getUsername(),
                user.getRole().name()
        );
    }

    @Override
    @Transactional
    public RegisterResponse register(RegisterRequest request) {
        String username = request.getUsername().trim();
        String email = request.getEmail().trim().toLowerCase();

        if (userRepository.existsByUsername(username)) {
            throw new DuplicateResourceException("Username already exists");
        }

        if (userRepository.existsByEmail(email)) {
            throw new DuplicateResourceException("Email already exists");
        }

        assertCanCreateRole(request.getRole());

        User user = User.builder()
                .username(username)
                .email(email)
                .password(passwordEncoder.encode(request.getPassword()))
                .role(request.getRole())
                .enabled(true)
                .active(true)
                .build();

        User savedUser = userRepository.save(user);
        log.info("User registered: {}", savedUser.getUsername());

        return new RegisterResponse(
                savedUser.getId(),
                savedUser.getUsername(),
                savedUser.getEmail(),
                savedUser.getRole().name()
        );
    }

    private void assertCanCreateRole(Role role) {
        if (role != Role.ADMIN) {
            return;
        }

        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();

        boolean currentUserIsAdmin = authentication != null
                && authentication.isAuthenticated()
                && authentication.getAuthorities().stream()
                .anyMatch(authority -> "ROLE_ADMIN".equals(authority.getAuthority()));

        if (!currentUserIsAdmin) {
            throw new AccessDeniedException("Only admins can create admin users");
        }
    }

    private java.util.Optional<User> findByUsernameOrEmail(String username) {
        if (username.contains("@")) {
            return userRepository.findByEmail(username.toLowerCase());
        }

        return userRepository.findByUsername(username);
    }
}
