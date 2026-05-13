package com.hrm.payroll.config;

import com.hrm.payroll.entity.Employee;
import com.hrm.payroll.entity.Role;
import com.hrm.payroll.entity.User;
import com.hrm.payroll.repository.EmployeeRepository;
import com.hrm.payroll.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.CommandLineRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.math.BigDecimal;
import java.util.List;

@Slf4j
@Configuration
@RequiredArgsConstructor
public class DataLoader {

    // ── Privileged account seed values — injected from environment ───────────
    // Never hard-coded here; set via .env (dev) or docker-compose env block (prod).

    @Value("${SUPER_ADMIN_USERNAME}")
    private String superAdminUsername;

    @Value("${SUPER_ADMIN_EMAIL}")
    private String superAdminEmail;

    @Value("${SUPER_ADMIN_PASSWORD}")
    private String superAdminPassword;

    @Value("${ADMIN_USERNAME}")
    private String adminUsername;

    @Value("${ADMIN_EMAIL}")
    private String adminEmail;

    @Value("${ADMIN_PASSWORD}")
    private String adminPassword;

    // ── Injected beans ───────────────────────────────────────────────────────

    private final UserRepository userRepository;
    private final EmployeeRepository employeeRepository;
    private final PasswordEncoder passwordEncoder;

    // ── Always runs (all profiles) ───────────────────────────────────────────

    /**
     * Seeds the two privileged system accounts on every startup.
     * Skips creation if the username or email already exists,
     * so restarting the application is safe.
     */
    @Bean
    public CommandLineRunner seedPrivilegedUsers() {
        return args -> {
            createUserIfMissing(superAdminUsername, superAdminEmail, superAdminPassword, Role.SUPER_ADMIN);
            createUserIfMissing(adminUsername, adminEmail, adminPassword, Role.ADMIN);
        };
    }

    // ── Dev profile only ─────────────────────────────────────────────────────

    /**
     * Seeds demo employees for local development.
     * Never runs in production (SPRING_PROFILES_ACTIVE=prod).
     */
    @Bean
    @Profile("dev")
    public CommandLineRunner seedDemoEmployees() {
        return args -> {
            if (employeeRepository.count() > 0) {
                return; // already seeded
            }

            List<Employee> employees = List.of(
                    Employee.builder()
                            .name("Rahim Uddin")
                            .email("rahim@example.com")
                            .department("IT")
                            .designation("Software Engineer")
                            .salary(BigDecimal.valueOf(50000))
                            .build(),

                    Employee.builder()
                            .name("Karim Hasan")
                            .email("karim@example.com")
                            .department("HR")
                            .designation("HR Manager")
                            .salary(BigDecimal.valueOf(45000))
                            .build(),

                    Employee.builder()
                            .name("Salma Akter")
                            .email("salma@example.com")
                            .department("Finance")
                            .designation("Accountant")
                            .salary(BigDecimal.valueOf(40000))
                            .build(),

                    Employee.builder()
                            .name("Tanvir Ahmed")
                            .email("tanvir@example.com")
                            .department("IT")
                            .designation("Backend Developer")
                            .salary(BigDecimal.valueOf(55000))
                            .build(),

                    Employee.builder()
                            .name("Mina Begum")
                            .email("mina@example.com")
                            .department("Admin")
                            .designation("Office Assistant")
                            .salary(BigDecimal.valueOf(30000))
                            .build()
            );

            employeeRepository.saveAll(employees);
            log.info("Demo employees seeded ({} records)", employees.size());
        };
    }

    // ── Helpers ──────────────────────────────────────────────────────────────

    private void createUserIfMissing(String username, String email, String password, Role role) {
        String trimmedUsername = username.trim();
        String normalizedEmail = email.trim().toLowerCase();

        if (userRepository.existsByUsername(trimmedUsername)
                || userRepository.existsByEmail(normalizedEmail)) {
            return;
        }

        User user = User.builder()
                .username(trimmedUsername)
                .email(normalizedEmail)
                .password(passwordEncoder.encode(password))
                .role(role)
                .active(true)
                .build();

        userRepository.save(user);
        log.info("Seeded {} account: {}", role.name(), trimmedUsername);
    }
}
