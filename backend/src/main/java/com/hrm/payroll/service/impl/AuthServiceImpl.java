package com.hrm.payroll.service.impl;

import com.hrm.payroll.dto.*;
import com.hrm.payroll.entity.RefreshToken;
import com.hrm.payroll.entity.Role;
import com.hrm.payroll.entity.User;
import com.hrm.payroll.exception.AuthenticationFailedException;
import com.hrm.payroll.exception.BadRequestException;
import com.hrm.payroll.exception.DuplicateResourceException;
import com.hrm.payroll.repository.UserRepository;
import com.hrm.payroll.security.CookieHelper;
import com.hrm.payroll.security.LoginRateLimiter;
import com.hrm.payroll.security.RoleSecurityService;
import com.hrm.payroll.service.*;
import jakarta.servlet.http.HttpServletResponse;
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
    private final RefreshTokenService refreshTokenService;
    private final TokenBlacklistService tokenBlacklistService;
    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final RoleSecurityService roleSecurityService;

    private final LoginRateLimiter rateLimiter;
    private final CookieHelper cookieHelper;


    @Override
    @Transactional
    public AuthResponse login(AuthRequest request, HttpServletResponse response) {
        String username = request.getUsername().trim();
        String ip = request.getClientIp();

        if (!rateLimiter.isAllowed(ip)) {
            log.warn("Rate limit exceeded for IP: {}", ip);
            throw new AuthenticationFailedException("Too many login attempts — please try again later");
        }

        try {
            authenticationManager.authenticate(
                    new UsernamePasswordAuthenticationToken(username, request.getPassword())
            );
        } catch (DisabledException ex) {
            rateLimiter.recordFailure(ip);
            log.warn("Disabled account login attempt: {}", username);
            throw new AuthenticationFailedException("Account is disabled");
        } catch (BadCredentialsException ex) {
            rateLimiter.recordFailure(ip);
            log.warn("Invalid login attempt: {}", username);
            throw new AuthenticationFailedException("Invalid username or password");
        }

        User user = userRepository.findByUsernameOrEmail(username)
                .orElseThrow(() -> new AuthenticationFailedException("Invalid username or password"));

        rateLimiter.recordSuccess(ip);

        String accessToken = jwtService.generateToken(user.getUsername(), user.getRole().name());
        RefreshToken refreshToken = refreshTokenService.create(user);

        cookieHelper.addRefreshTokenCookie(response, refreshToken.getToken());

        log.info("User logged in: {}", user.getUsername());

        return new AuthResponse(
                accessToken,
                "Bearer",
                jwtService.getExpirationSeconds(),
                user.getUsername(),
                user.getRole().name()
        );
    }

    @Override
    @Transactional
    public RefreshResponse refresh(String rawRefreshToken, HttpServletResponse response) {
        RefreshToken rotated = refreshTokenService.rotate(rawRefreshToken);
        User user = rotated.getUser();

        String newAccessToken = jwtService.generateToken(user.getUsername(), user.getRole().name());
        cookieHelper.addRefreshTokenCookie(response, rotated.getToken());

        return new RefreshResponse(newAccessToken, "Bearer", jwtService.getExpirationSeconds());
    }

    @Override
    @Transactional
    public LogoutResponse logout(String rawRefreshToken, String accessToken, HttpServletResponse response) {
        if (rawRefreshToken != null) {
            refreshTokenService.revokeByToken(rawRefreshToken);
        }

        if (accessToken != null) {
            try {
                String jti = jwtService.extractJti(accessToken);
                tokenBlacklistService.blacklist(jti, jwtService.extractExpiry(accessToken));
            } catch (Exception ignored) {
                // Malformed / already-expired token — nothing to blacklist
            }
        }

        cookieHelper.clearRefreshTokenCookie(response);
        return new LogoutResponse("Logged out successfully");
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

    @Override
    @Transactional
    public ChangePasswordResponse changePassword(String username, ChangePasswordRequest request, String accessToken) {
        if (!request.getNewPassword().equals(request.getConfirmPassword())) {
            throw new BadRequestException("New password and confirm password do not match");
        }

        User user = userRepository.findByUsername(username)
                .orElseThrow(() -> new AuthenticationFailedException("User not found"));

        if (!passwordEncoder.matches(request.getCurrentPassword(), user.getPassword())) {
            throw new BadRequestException("Current password is incorrect");
        }

        if (passwordEncoder.matches(request.getNewPassword(), user.getPassword())) {
            throw new BadRequestException("New password must be different from the current password");
        }

        user.setPassword(passwordEncoder.encode(request.getNewPassword()));
        userRepository.save(user);

        // Revoke all refresh tokens so other sessions are forced to log in again
        refreshTokenService.revokeAllForUser(user);

        // Immediately blacklist the caller's current access token so it cannot be
        // reused even within the remaining TTL window
        if (accessToken != null) {
            try {
                String jti = jwtService.extractJti(accessToken);
                tokenBlacklistService.blacklist(jti, jwtService.extractExpiry(accessToken));
            } catch (Exception ignored) {
                // Malformed or already-expired token — nothing to blacklist
            }
        }

        log.info("Password changed for user: {}", username);
        return new ChangePasswordResponse("Password changed successfully. Please log in again.");
    }

    private void assertCanCreateRole(Role role) {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();

        if (!roleSecurityService.canCreateRole(authentication, role)) {
            throw new AccessDeniedException("Current user cannot create requested role: " + role.name());
        }
    }

}
