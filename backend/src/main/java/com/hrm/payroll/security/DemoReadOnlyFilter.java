package com.hrm.payroll.security;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.time.LocalDateTime;
import java.util.Set;

/**
 * Rejects every state-changing request made by a demo account. Working on the HTTP method,
 * rather than listing endpoints, means a new write endpoint is covered without anyone
 * remembering to protect it. Must run after {@link JwtAuthFilter}.
 */
@Component
@RequiredArgsConstructor
public class DemoReadOnlyFilter extends OncePerRequestFilter {

    public static final String MESSAGE = "This is a read-only demo account. Changes are disabled.";

    private static final Set<String> SAFE_METHODS = Set.of("GET", "HEAD", "OPTIONS");

    /**
     * Session handling, reading a sentence into a form, asking a question, and ticking off one's own
     * notifications as read: none of these changes anything other people see.
     */
    private static final Set<String> NON_CHANGING_PATHS =
            Set.of("/api/auth/login", "/api/auth/refresh", "/api/auth/logout", "/api/leaves/draft",
                    "/api/chat", "/api/notifications/read");

    private final DemoAccounts demoAccounts;

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
                                    FilterChain filterChain) throws ServletException, IOException {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();

        if (authentication != null
                && demoAccounts.isReadOnly(authentication.getName())
                && !SAFE_METHODS.contains(request.getMethod())
                && !NON_CHANGING_PATHS.contains(request.getRequestURI().substring(request.getContextPath().length()))) {
            response.setStatus(HttpStatus.FORBIDDEN.value());
            response.setContentType(MediaType.APPLICATION_JSON_VALUE);
            response.getWriter().write("""
                    {"timestamp":"%s","status":403,"error":"FORBIDDEN","message":"%s"}
                    """.formatted(LocalDateTime.now(), MESSAGE));
            return;
        }

        filterChain.doFilter(request, response);
    }
}
