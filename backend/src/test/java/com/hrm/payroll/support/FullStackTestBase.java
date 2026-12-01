package com.hrm.payroll.support;

import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.junit.jupiter.Container;

/**
 * {@link PostgresTestBase} plus a real Redis container, for tests that start the whole
 * application (token blacklist and login rate limiting are Redis-backed).
 */
public abstract class FullStackTestBase extends PostgresTestBase {

    @Container
    @ServiceConnection(name = "redis")
    static final GenericContainer<?> REDIS =
            new GenericContainer<>("redis:7-alpine").withExposedPorts(6379);
}
