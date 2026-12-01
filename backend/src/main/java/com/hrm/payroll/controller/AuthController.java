package com.hrm.payroll.controller;

import com.hrm.payroll.dto.*;
import com.hrm.payroll.exception.AuthenticationFailedException;
import com.hrm.payroll.security.CookieHelper;
import com.hrm.payroll.service.AuthService;
import com.hrm.payroll.service.PasswordResetService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.Set;

@RestController
@RequestMapping("/api/auth")
@RequiredArgsConstructor
public class AuthController {

    private final AuthService authService;
    private final PasswordResetService passwordResetService;
    private final CookieHelper cookieHelper;

    /** IPs allowed to set X-Forwarded-For (e.g. your nginx/load-balancer container IP). */
    @Value("${auth.trusted-proxy-ips:}")
    private Set<String> trustedProxyIps;

    @PostMapping("/login")
    public ResponseEntity<AuthResponse> login(
            @Valid @RequestBody AuthRequest request,
            HttpServletRequest httpRequest,
            HttpServletResponse httpResponse) {

        request.setClientIp(resolveClientIp(httpRequest));
        return ResponseEntity.ok(authService.login(request, httpResponse));
    }

    @PostMapping("/refresh")
    public ResponseEntity<RefreshResponse> refresh(
            HttpServletRequest httpRequest,
            HttpServletResponse httpResponse) {

        String rawToken = cookieHelper.extractRefreshToken(httpRequest)
                .orElseThrow(() -> new AuthenticationFailedException("Refresh token missing"));

        return ResponseEntity.ok(authService.refresh(rawToken, httpResponse));
    }

    @PostMapping("/logout")
    public ResponseEntity<LogoutResponse> logout(
            HttpServletRequest httpRequest,
            HttpServletResponse httpResponse) {

        String rawRefreshToken = cookieHelper.extractRefreshToken(httpRequest).orElse(null);
        String accessToken = extractBearerToken(httpRequest);

        return ResponseEntity.ok(authService.logout(rawRefreshToken, accessToken, httpResponse));
    }

    @PostMapping("/register")
    public ResponseEntity<RegisterResponse> register(@Valid @RequestBody RegisterRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(authService.register(request));
    }

    @PostMapping("/forgot-password")
    public ResponseEntity<ForgotPasswordResponse> forgotPassword(
            @Valid @RequestBody ForgotPasswordRequest request) {
        passwordResetService.requestPasswordReset(request);
        return ResponseEntity.ok(new ForgotPasswordResponse(
                "If an account with that email exists, a reset link has been sent."));
    }

    @PostMapping("/reset-password")
    public ResponseEntity<ResetPasswordResponse> resetPassword(
            @Valid @RequestBody ResetPasswordRequest request) {
        passwordResetService.resetPassword(request);
        return ResponseEntity.ok(new ResetPasswordResponse(
                "Password has been reset successfully. Please log in with your new password."));
    }

    @PostMapping("/change-password")
    public ResponseEntity<ChangePasswordResponse> changePassword(
            Authentication authentication,
            @Valid @RequestBody ChangePasswordRequest request,
            HttpServletRequest httpRequest) {
        // JwtAuthFilter stores the username as the principal, so read it from the Authentication
        // like every other controller. A UserDetails principal is never present.
        String accessToken = extractBearerToken(httpRequest);
        return ResponseEntity.ok(authService.changePassword(authentication.getName(), request, accessToken));
    }

    private String resolveClientIp(HttpServletRequest request) {
        String remoteAddr = request.getRemoteAddr();
        if (!trustedProxyIps.isEmpty() && trustedProxyIps.contains(remoteAddr)) {
            String forwarded = request.getHeader("X-Forwarded-For");
            if (forwarded != null && !forwarded.isBlank()) {
                return forwarded.split(",")[0].trim();
            }
        }
        return remoteAddr;
    }

    private String extractBearerToken(HttpServletRequest request) {
        String header = request.getHeader("Authorization");
        if (header != null && header.startsWith("Bearer ")) {
            return header.substring(7);
        }
        return null;
    }
}
