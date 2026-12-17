package com.hrm.payroll.security;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.time.LocalDateTime;
import java.util.Set;

/**
 * Refuses every request from an account that still has the temporary password HR chose, except
 * changing that password and signing out. Doing this on the server, not only in the page, means a
 * script holding the token gets nowhere either. Must run after {@link JwtAuthFilter}.
 */
@Component
public class PasswordChangeRequiredFilter extends OncePerRequestFilter {

    public static final String CODE = "PASSWORD_CHANGE_REQUIRED";
    public static final String MESSAGE = "Change your temporary password before continuing.";

    private static final Set<String> ALLOWED_PATHS =
            Set.of("/api/auth/change-password", "/api/auth/logout", "/api/auth/refresh");

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
                                    FilterChain filterChain) throws ServletException, IOException {
        boolean mustChange = Boolean.TRUE.equals(request.getAttribute(JwtAuthFilter.PASSWORD_CHANGE_REQUIRED));
        String path = request.getRequestURI().substring(request.getContextPath().length());

        if (mustChange && !"OPTIONS".equals(request.getMethod()) && !ALLOWED_PATHS.contains(path)) {
            response.setStatus(HttpStatus.FORBIDDEN.value());
            response.setContentType(MediaType.APPLICATION_JSON_VALUE);
            response.getWriter().write("""
                    {"timestamp":"%s","status":403,"error":"%s","message":"%s"}
                    """.formatted(LocalDateTime.now(), CODE, MESSAGE));
            return;
        }

        filterChain.doFilter(request, response);
    }
}
