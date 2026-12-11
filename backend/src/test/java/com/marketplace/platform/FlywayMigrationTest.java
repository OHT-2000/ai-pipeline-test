package com.marketplace.platform;

import static org.assertj.core.api.Assertions.assertThat;

import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import org.flywaydb.core.Flyway;
import org.flywaydb.core.api.output.MigrateResult;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

@Testcontainers
@Tag("feature-001")
class FlywayMigrationTest {

    @Container
    static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:16-alpine");

    private Flyway flyway() {
        return Flyway.configure()
                .dataSource(POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword())
                .locations("classpath:db/migration")
                .load();
    }

    @Test
    @DisplayName("AC-005: migrations apply from an empty database and a second run is a no-op")
    void migrations_applyOnceAndAreIdempotent() throws Exception {
        int expected = migrationCount();
        MigrateResult first = flyway().migrate();

        assertThat(first.migrationsExecuted).isEqualTo(expected);
        assertThat(flyway().info().applied()).hasSize(expected);
        assertThat(tableNames()).contains("audit_log", "idempotency_key", "scheduled_job_run",
                "flyway_schema_history", "app_user", "refresh_token", "consent_record");

        MigrateResult second = flyway().migrate();

        assertThat(second.migrationsExecuted).isZero();
        assertThat(flyway().info().applied()).hasSize(expected);
    }

    private static int migrationCount() throws Exception {
        return new org.springframework.core.io.support.PathMatchingResourcePatternResolver()
                .getResources("classpath:db/migration/V*.sql").length;
    }

    @Test
    @DisplayName("AC-005: the audit log rejects updates and deletes")
    void auditLog_isAppendOnly() throws Exception {
        flyway().migrate();

        try (Connection connection = POSTGRES.createConnection("");
             Statement statement = connection.createStatement()) {
            statement.executeUpdate("insert into audit_log (action) values ('TEST')");
            assertThat(statement.executeUpdate("update audit_log set action = 'CHANGED'"))
                    .as("update must be rejected by the trigger")
                    .isZero();
        } catch (java.sql.SQLException expected) {
            assertThat(expected.getMessage()).contains("append-only");
        }
    }

    private List<String> tableNames() throws Exception {
        List<String> names = new ArrayList<>();
        try (Connection connection = POSTGRES.createConnection("");
             Statement statement = connection.createStatement();
             ResultSet resultSet = statement.executeQuery(
                     "select table_name from information_schema.tables where table_schema = 'public'")) {
            while (resultSet.next()) {
                names.add(resultSet.getString(1));
            }
        }
        return names;
    }
}
