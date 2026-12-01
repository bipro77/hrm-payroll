package com.hrm.payroll;

import com.hrm.payroll.support.FullStackTestBase;
import org.flywaydb.core.Flyway;
import org.flywaydb.core.api.MigrationInfo;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Boots the whole application against real PostgreSQL 16 and Redis containers.
 *
 * This is the check the README used to ask people to do by hand: every Flyway migration
 * applies to an empty database, and Hibernate's {@code ddl-auto=validate} accepts the result,
 * so entities and migrations cannot drift apart unnoticed.
 */
@SpringBootTest(properties = FullStackTestBase.NO_ENV_FILE)
class HrmPayrollApplicationTests extends FullStackTestBase {

    @Autowired
    private Flyway flyway;

    @Test
    void contextLoadsAndEveryMigrationAppliesToARealDatabase() {
        MigrationInfo[] applied = flyway.info().applied();

        assertThat(flyway.info().pending()).as("pending migrations").isEmpty();
        assertThat(applied).as("applied migrations").hasSizeGreaterThanOrEqualTo(3);
        assertThat(applied).allSatisfy(m -> assertThat(m.getState().isApplied()).isTrue());
    }
}
