package ir.ArkByte.hamyar.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.net.URI;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.Statement;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import org.flywaydb.core.Flyway;
import org.flywaydb.core.api.MigrationVersion;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;

/** Verifies V33-to-V34 preserves pre-existing commission-policy history on PostgreSQL. */
@EnabledIfEnvironmentVariable(named = "HAMYAR_PG_TEST_URL", matches = "jdbc:postgresql:.*")
class CommissionPolicyMigrationUpgradePostgresIntegrationTest {

    @Test
    void v33ToV34PreservesSeveralHistoricalPoliciesAndTheActiveVersion() throws Exception {
        String sourceUrl = requiredEnvironment("HAMYAR_PG_TEST_URL");
        String username = requiredEnvironment("HAMYAR_PG_TEST_USERNAME");
        String password = requiredEnvironment("HAMYAR_PG_TEST_PASSWORD");
        String adminUsername = requiredEnvironment("HAMYAR_PG_TEST_ADMIN_USERNAME");
        String adminPassword = requiredEnvironment("HAMYAR_PG_TEST_ADMIN_PASSWORD");
        URI source = URI.create(sourceUrl.substring("jdbc:".length()));
        String authority = source.getRawAuthority();
        String query = source.getRawQuery() == null ? "" : "?" + source.getRawQuery();
        String databaseName = "hamyar_commission_v33_" + UUID.randomUUID().toString().replace("-", "");
        String maintenanceUrl = "jdbc:postgresql://" + authority + "/postgres" + query;
        String databaseUrl = "jdbc:postgresql://" + authority + "/" + databaseName + query;
        boolean created = false;
        try {
            createDatabase(maintenanceUrl, adminUsername, adminPassword, databaseName, username);
            created = true;

            Flyway v33 = Flyway.configure()
                    .dataSource(databaseUrl, username, password)
                    .locations("classpath:db/migration")
                    .target(MigrationVersion.fromVersion("33"))
                    .load();
            v33.migrate();
            assertEquals("33", v33.info().current().getVersion().getVersion());

            seedHistoricalPolicies(databaseUrl, username, password, databaseName);
            List<PolicyRow> before = readPolicies(databaseUrl, username, password);
            assertEquals(3, before.size());
            assertEquals(1L, before.stream().filter(PolicyRow::active).count());

            Flyway latest = Flyway.configure()
                    .dataSource(databaseUrl, username, password)
                    .locations("classpath:db/migration")
                    .target(MigrationVersion.fromVersion("34"))
                    .load();
            latest.migrate();
            latest.validate();
            assertEquals("34", latest.info().current().getVersion().getVersion());

            List<PolicyRow> after = readPolicies(databaseUrl, username, password);
            assertEquals(before, after);
            assertEquals(1L, after.stream().filter(PolicyRow::active).count());
            assertFalse(after.get(0).active());
            assertFalse(after.get(1).active());
            assertTrue(after.get(2).active());
        } finally {
            if (created) {
                dropDatabase(maintenanceUrl, adminUsername, adminPassword, databaseName);
            }
        }
    }

    private static void createDatabase(String maintenanceUrl, String adminUsername, String adminPassword,
                                       String databaseName, String owner) throws Exception {
        try (Connection connection = DriverManager.getConnection(
                maintenanceUrl, adminUsername, adminPassword);
             Statement statement = connection.createStatement()) {
            statement.execute("CREATE DATABASE \"" + databaseName + "\" OWNER \""
                    + owner.replace("\"", "\"\"") + "\"");
        }
    }

    private static void seedHistoricalPolicies(String url, String username, String password,
                                               String suffix) throws Exception {
        try (Connection connection = DriverManager.getConnection(url, username, password)) {
            connection.setAutoCommit(false);
            long adminId;
            try (PreparedStatement statement = connection.prepareStatement(
                    "insert into users(email, password_hash, full_name, national_id, role_id) "
                            + "values (?, 'migration-test-hash', 'Commission migration admin', ?, "
                            + "(select id from roles where name='ADMIN')) returning id")) {
                statement.setString(1, "commission-migration-" + suffix + "@example.test");
                statement.setString(2, "9012345678");
                try (var result = statement.executeQuery()) {
                    if (!result.next()) {
                        throw new IllegalStateException("Expected the migration fixture admin row");
                    }
                    adminId = result.getLong(1);
                }
            }

            Instant createdAt = Instant.parse("2025-01-01T00:00:00Z");
            insertPolicy(connection, 1, "5.00", false, adminId, createdAt);
            insertPolicy(connection, 2, "7.50", false, adminId, createdAt.plusSeconds(60));
            insertPolicy(connection, 3, "10.00", true, adminId, createdAt.plusSeconds(120));
            connection.commit();
        }
    }

    private static void insertPolicy(Connection connection, long version, String rate, boolean active,
                                     long adminId, Instant createdAt) throws Exception {
        try (PreparedStatement statement = connection.prepareStatement(
                "insert into commission_policies(version, rate, active, created_by, created_at) "
                        + "values (?, ?, ?, ?, ?)")) {
            statement.setLong(1, version);
            statement.setBigDecimal(2, new java.math.BigDecimal(rate));
            statement.setBoolean(3, active);
            statement.setLong(4, adminId);
            statement.setTimestamp(5, Timestamp.from(createdAt));
            statement.executeUpdate();
        }
    }

    private static List<PolicyRow> readPolicies(String url, String username, String password) throws Exception {
        List<PolicyRow> result = new ArrayList<>();
        try (Connection connection = DriverManager.getConnection(url, username, password);
             Statement statement = connection.createStatement();
             var rows = statement.executeQuery(
                     "select version, rate, active, created_by, created_at "
                             + "from commission_policies order by version")) {
            while (rows.next()) {
                result.add(new PolicyRow(rows.getLong("version"), rows.getBigDecimal("rate"),
                        rows.getBoolean("active"), rows.getLong("created_by"),
                        rows.getTimestamp("created_at").toInstant()));
            }
        }
        return List.copyOf(result);
    }

    private static void dropDatabase(String maintenanceUrl, String adminUsername, String adminPassword,
                                     String databaseName) {
        try (Connection connection = DriverManager.getConnection(
                maintenanceUrl, adminUsername, adminPassword);
             Statement statement = connection.createStatement()) {
            statement.execute("DROP DATABASE IF EXISTS \"" + databaseName + "\" WITH (FORCE)");
        } catch (Exception exception) {
            throw new IllegalStateException("Unable to drop the disposable commission migration database", exception);
        }
    }

    private static String requiredEnvironment(String name) {
        String value = System.getenv(name);
        if (value == null || value.isBlank()) {
            throw new IllegalStateException(name + " must be configured for PostgreSQL migration tests");
        }
        return value;
    }

    private record PolicyRow(long version, java.math.BigDecimal rate, boolean active,
                             long createdBy, Instant createdAt) { }
}
