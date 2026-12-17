package com.hrm.payroll.config;

import com.hrm.payroll.entity.Role;
import com.hrm.payroll.security.DemoReadOnlyFilter;
import com.hrm.payroll.security.PasswordChangeRequiredFilter;
import com.hrm.payroll.security.JwtAuthFilter;
import com.hrm.payroll.service.impl.CustomUserDetailsService;
import jakarta.servlet.DispatcherType;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.dao.DaoAuthenticationProvider;
import org.springframework.security.config.annotation.authentication.configuration.AuthenticationConfiguration;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.access.AccessDeniedHandler;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.web.cors.*;

import java.io.IOException;
import java.time.LocalDateTime;
import java.util.List;

@Configuration
@EnableMethodSecurity
@RequiredArgsConstructor
public class SecurityConfig {

    private final JwtAuthFilter jwtAuthFilter;
    private final DemoReadOnlyFilter demoReadOnlyFilter;
    private final PasswordChangeRequiredFilter passwordChangeRequiredFilter;
    private final CustomUserDetailsService userDetailsService;

    @Value("${cors.allowed-origins:http://localhost:3000,http://localhost:5173}")
    private String[] allowedOrigins;

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        http
                .csrf(AbstractHttpConfigurer::disable)
                .cors(cors -> cors.configurationSource(corsConfigurationSource()))
                .sessionManagement(session ->
                        session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authenticationProvider(daoAuthenticationProvider())
                .exceptionHandling(ex -> ex
                        .authenticationEntryPoint(authenticationEntryPoint())
                        .accessDeniedHandler(accessDeniedHandler()))
                .authorizeHttpRequests(auth -> auth

                        // An event stream finishes on a second, internal dispatch of a request
                        // that was already authorised when it opened.
                        .dispatcherTypeMatchers(DispatcherType.ASYNC).permitAll()

                        // ── Public auth endpoints ────────────────────────────────────
                        .requestMatchers(HttpMethod.POST, "/api/auth/login").permitAll()
                        .requestMatchers(HttpMethod.POST, "/api/auth/refresh").permitAll()
                        .requestMatchers(HttpMethod.POST, "/api/auth/logout").permitAll()
                        .requestMatchers(HttpMethod.POST, "/api/auth/forgot-password").permitAll()
                        .requestMatchers(HttpMethod.POST, "/api/auth/reset-password").permitAll()

                        // ── User registration ────────────────────────────────────────
                        .requestMatchers(HttpMethod.POST, "/api/auth/register")
                        .hasAnyRole(Role.USER_REGISTRATION_ROLES)

                        // ── Admin endpoints ──────────────────────────────────────────
                        .requestMatchers("/api/admin/**")
                        .hasAnyRole(Role.ADMINISTRATION_ROLES)

                        // ── User-facing endpoints ────────────────────────────────────
                        .requestMatchers("/api/user/**")
                        .hasAnyRole(Role.EMPLOYEE_READ_ROLES)

                        // ── Employee APIs ────────────────────────────────────────────
                        .requestMatchers(HttpMethod.GET, "/api/employees/**")
                        .hasAnyRole(Role.EMPLOYEE_READ_ROLES)

                        .requestMatchers(HttpMethod.POST, "/api/employees/**")
                        .hasAnyRole(Role.EMPLOYEE_WRITE_ROLES)

                        .requestMatchers(HttpMethod.PUT, "/api/employees/**")
                        .hasAnyRole(Role.EMPLOYEE_WRITE_ROLES)

                        .requestMatchers(HttpMethod.DELETE, "/api/employees/**")
                        .hasAnyRole(Role.EMPLOYEE_DELETE_ROLES)

                        .anyRequest().authenticated()
                )
                .addFilterBefore(jwtAuthFilter, UsernamePasswordAuthenticationFilter.class)
                .addFilterAfter(passwordChangeRequiredFilter, JwtAuthFilter.class)
                .addFilterAfter(demoReadOnlyFilter, PasswordChangeRequiredFilter.class);

        return http.build();
    }

    @Bean
    public AuthenticationManager authenticationManager(AuthenticationConfiguration config) throws Exception {
        return config.getAuthenticationManager();
    }

    private DaoAuthenticationProvider daoAuthenticationProvider() {
        DaoAuthenticationProvider provider = new DaoAuthenticationProvider();
        provider.setUserDetailsService(userDetailsService);
        provider.setPasswordEncoder(passwordEncoder());
        return provider;
    }

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    @Bean
    public AuthenticationEntryPoint authenticationEntryPoint() {
        return (request, response, authException) ->
                writeSecurityError(response, HttpStatus.UNAUTHORIZED, "UNAUTHORIZED", "Authentication is required");
    }

    @Bean
    public AccessDeniedHandler accessDeniedHandler() {
        return (request, response, accessDeniedException) ->
                writeSecurityError(response, HttpStatus.FORBIDDEN, "FORBIDDEN", "You do not have permission to access this resource");
    }

    @Bean
    public CorsConfigurationSource corsConfigurationSource() {
        CorsConfiguration config = new CorsConfiguration();
        config.setAllowedOrigins(List.of(allowedOrigins));
        config.setAllowedMethods(List.of("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS"));
        config.setAllowedHeaders(List.of("*"));
        // So a front end on another origin can still read how long a login lockout lasts.
        config.setExposedHeaders(List.of("Retry-After"));
        // Required so the browser sends the refreshToken cookie on /api/auth/refresh
        config.setAllowCredentials(true);

        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/**", config);
        return source;
    }

    private void writeSecurityError(
            HttpServletResponse response,
            HttpStatus status,
            String error,
            String message) throws IOException {
        response.setStatus(status.value());
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.getWriter().write("""
                {"timestamp":"%s","status":%d,"error":"%s","message":"%s"}
                """.formatted(LocalDateTime.now(), status.value(), error, message));
    }
}
