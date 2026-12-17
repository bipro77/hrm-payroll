package com.hrm.payroll.security;

import com.hrm.payroll.entity.User;
import com.hrm.payroll.repository.UserRepository;
import com.hrm.payroll.service.JwtService;
import com.hrm.payroll.service.TokenBlacklistService;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpMethod;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.authentication.WebAuthenticationDetailsSource;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.Collections;

@Slf4j
@Component
@RequiredArgsConstructor
public class JwtAuthFilter extends OncePerRequestFilter {

    private static final String AUTH_HEADER   = "Authorization";
    private static final String BEARER_PREFIX = "Bearer ";

    /** Request attribute read by {@link PasswordChangeRequiredFilter}. */
    static final String PASSWORD_CHANGE_REQUIRED = "passwordChangeRequired";

    private final JwtService jwtService;
    private final TokenBlacklistService tokenBlacklist;
    private final UserRepository userRepository;

    @Override
    protected void doFilterInternal(
            @NonNull HttpServletRequest request,
            @NonNull HttpServletResponse response,
            @NonNull FilterChain filterChain)
            throws ServletException, IOException {

        // Browsers send OPTIONS before actual requests; blocking it causes CORS failure.
        if (HttpMethod.OPTIONS.matches(request.getMethod())) {
            filterChain.doFilter(request, response);
            return;
        }

        try {
            String token = extractToken(request);

            if (token == null) {
                filterChain.doFilter(request, response);
                return;
            }

            String username = jwtService.extractUsername(token);
            String role     = jwtService.extractRole(token);
            String jti      = jwtService.extractJti(token);

            if (username != null
                    && role != null
                    && jti != null
                    && SecurityContextHolder.getContext().getAuthentication() == null
                    && !tokenBlacklist.isBlacklisted(jti)          // revoked on logout
                    && jwtService.validateToken(token, username)) {

                // The token proves identity only. Role and active status come from the
                // database so demotions and deactivations apply on the next request.
                User user = userRepository.findByUsername(username).orElse(null);
                if (user != null && user.isActive()) {
                    SecurityContextHolder.getContext().setAuthentication(
                            buildAuthentication(request, username, user.getRole().name())
                    );
                    request.setAttribute(PASSWORD_CHANGE_REQUIRED, user.isMustChangePassword());
                }
            }

        } catch (Exception ex) {
            log.warn("JWT authentication failed: {}", ex.getMessage());
        }

        filterChain.doFilter(request, response);
    }

    private String extractToken(HttpServletRequest request) {
        String header = request.getHeader(AUTH_HEADER);
        return (header != null && header.startsWith(BEARER_PREFIX))
                ? header.substring(BEARER_PREFIX.length())
                : null;
    }

    private UsernamePasswordAuthenticationToken buildAuthentication(
            HttpServletRequest request, String username, String role) {

        SimpleGrantedAuthority authority =
                new SimpleGrantedAuthority(com.hrm.payroll.entity.Role.AUTHORITY_PREFIX + role);

        UsernamePasswordAuthenticationToken authToken =
                new UsernamePasswordAuthenticationToken(
                        username, null, Collections.singletonList(authority));

        authToken.setDetails(new WebAuthenticationDetailsSource().buildDetails(request));
        return authToken;
    }
}
