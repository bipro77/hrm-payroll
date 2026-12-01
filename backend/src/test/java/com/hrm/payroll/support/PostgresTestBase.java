package com.hrm.payroll.support;

import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.nio.charset.StandardCharsets;
import java.util.Base64;

/**
 * Starts a real PostgreSQL 16 container for integration tests, so Flyway migrations and
 * Hibernate's schema validation run against the same database engine as production.
 *
 * Needs a running Docker. Without Docker the annotated tests are skipped (not failed),
 * so unit tests still run on a machine without it. CI must provide Docker.
 *
 * Tests are hermetic: the test profile loads neither the dev nor the prod settings, and each
 * subclass sets {@code spring.config.import} so the developer's real {@code .env} is never read.
 * All credentials below are throwaway test values for an ephemeral container.
 *
 * Each test class gets its own containers, so the Spring context is closed after every class
 * ({@code @DirtiesContext}). Otherwise two classes with the same configuration would share one
 * cached context that still points at the first class's containers, which are already stopped.
 */
@ActiveProfiles("test")
@Testcontainers(disabledWithoutDocker = true)
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
public abstract class PostgresTestBase {

    /** Points Spring's optional .env import at a file that does not exist. */
    public static final String NO_ENV_FILE = "spring.config.import=optional:file:./no-such-env-file.properties";

    @Container
    @ServiceConnection
    static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:16-alpine");

    // The jwt secret must be Base64 and long enough for HS256 (at least 32 bytes).
    private static final String TEST_JWT_SECRET = Base64.getEncoder().encodeToString(
            "test-only-jwt-secret-never-used-outside-the-test-suite-0123456789"
                    .getBytes(StandardCharsets.UTF_8));

    @DynamicPropertySource
    static void commonTestProperties(DynamicPropertyRegistry registry) {
        // Same schema mode as production: the entities must match what the migrations create.
        registry.add("spring.jpa.hibernate.ddl-auto", () -> "validate");
        registry.add("spring.flyway.baseline-on-migrate", () -> "false");

        registry.add("jwt.secret", () -> TEST_JWT_SECRET);
        registry.add("JWT_SECRET", () -> TEST_JWT_SECRET);
        registry.add("MAIL_PASSWORD", () -> "unused-in-tests");

        // Accounts seeded by DataLoader on startup.
        registry.add("SUPER_ADMIN_USERNAME", () -> "test.superadmin");
        registry.add("SUPER_ADMIN_EMAIL", () -> "test.superadmin@example.test");
        registry.add("SUPER_ADMIN_PASSWORD", () -> "Super#Test1Pass");
        registry.add("ADMIN_USERNAME", () -> "test.admin");
        registry.add("ADMIN_EMAIL", () -> "test.admin@example.test");
        registry.add("ADMIN_PASSWORD", () -> "Admin#Test1Pass");
    }
}
