package ir.ArkByte.hamyar.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.net.URI;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.Statement;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

import ir.ArkByte.hamyar.support.AbstractPostgresIntegrationTest;
import ir.ArkByte.hamyar.payment.domain.RefundStatus;

import ir.ArkByte.hamyar.payment.repository.RefundTransactionRepository;
import ir.ArkByte.hamyar.payment.service.RefundClaimService;
import ir.ArkByte.hamyar.payment.service.RefundRequestStateService;

import org.flywaydb.core.Flyway;
import org.flywaydb.core.api.MigrationVersion;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.context.annotation.Import;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import com.zaxxer.hikari.HikariDataSource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import javax.sql.DataSource;

/** Exercises a real V32-to-current Flyway upgrade in a disposable PostgreSQL database. */
@DataJpaTest(properties = {
        "spring.flyway.enabled=true",
        "spring.jpa.hibernate.ddl-auto=validate"
})
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Import({RefundClaimService.class, RefundRequestStateService.class})
@Transactional(propagation = Propagation.NOT_SUPPORTED)
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class RefundMigrationUpgradePostgresIntegrationTest extends AbstractPostgresIntegrationTest {

    private static final String[] SIMULATED_DUE = {
            "sim-pending", "sim-failed", "sim-processing"
    };
    private static final String[] WALLET_IDS = {
            "wallet-pending", "wallet-failed", "wallet-processing", "wallet-succeeded"
    };
    private static UpgradeDatabase upgradeDatabase;

    @DynamicPropertySource
    static void postgresProperties(DynamicPropertyRegistry registry) {
        UpgradeDatabase database = database();
        registry.add("spring.datasource.url", database::jdbcUrl);
        registry.add("spring.datasource.username", database::username);
        registry.add("spring.datasource.password", database::password);
        registry.add("spring.datasource.driver-class-name", () -> "org.postgresql.Driver");
    }

    @Autowired private JdbcTemplate jdbc;
    @Autowired private Flyway flyway;
    @Autowired private RefundTransactionRepository refunds;
    @Autowired private RefundClaimService claims;
    @Autowired private DataSource dataSource;

    @Test
    void upgradesV32LegacyRefundsAndClaimsOnlyEligibleSimulatedRows() {
        assertEquals(0, flyway.info().pending().length,
                "the disposable V32 database must migrate to the latest migration");
        assertNotNull(flyway.info().current(), "Flyway must report an applied schema version");
        String latestVersion = flyway.info().current().getVersion().getVersion();
        assertTrue(MigrationVersion.fromVersion(latestVersion)
                        .compareTo(MigrationVersion.fromVersion("34")) >= 0,
                "the upgrade must pass the V34 refund migration, but was " + latestVersion);
        flyway.validate();

        assertRefund("sim-pending", "PENDING", 0, "SIMULATED");
        assertRefund("sim-failed", "FAILED", 2, "SIMULATED");
        assertRefund("sim-processing", "PROCESSING", 3, "SIMULATED");
        assertRefund("sim-succeeded", "SUCCEEDED", 4, "SIMULATED");
        assertRefund("sim-pending-exhausted", "EXHAUSTED", 5, "SIMULATED");
        assertRefund("sim-failed-exhausted", "EXHAUSTED", 7, "SIMULATED");
        assertRefund("wallet-pending", "PENDING", 0, "WALLET");
        assertRefund("wallet-failed", "FAILED", 4, "WALLET");
        assertRefund("wallet-processing", "PROCESSING", 3, "WALLET");
        assertRefund("wallet-succeeded", "SUCCEEDED", 1, "WALLET");

        assertEquals("LEGACY_FAILURE", failureCode("sim-failed-exhausted"));
        assertEquals("legacy failure details retained", failureMessage("sim-failed-exhausted"));
        assertEquals("REFUND_RETRY_EXHAUSTED", failureCode("sim-pending-exhausted"));
        assertNotNull(completedAt("sim-pending-exhausted"));
        assertTrue(claimToken("sim-pending-exhausted") == null);
        assertTrue(claimedAt("sim-pending-exhausted") == null);

        String statusConstraint = jdbc.queryForObject(
                "select pg_get_constraintdef(oid) from pg_constraint where conname='ck_refund_status'",
                String.class);
        String modeConstraint = jdbc.queryForObject(
                "select pg_get_constraintdef(oid) from pg_constraint where conname='ck_refund_execution_mode'",
                String.class);
        assertTrue(statusConstraint.contains("EXHAUSTED"));
        assertTrue(modeConstraint.contains("WALLET"));

        Instant now = Instant.now().plusSeconds(2 * 86_400L);
        var dueIds = refunds.findDueIds(now, now.minusSeconds(300), 25);
        for (String key : SIMULATED_DUE) {
            assertTrue(dueIds.contains(id(key)), key + " should remain eligible after migration");
        }
        for (String key : WALLET_IDS) {
            assertFalse(dueIds.contains(id(key)), key + " must not enter gateway selection");
        }
        assertFalse(dueIds.contains(id("sim-succeeded")));
        assertFalse(dueIds.contains(id("sim-pending-exhausted")));
        assertFalse(dueIds.contains(id("sim-failed-exhausted")));

        for (String key : WALLET_IDS) {
            assertTrue(claims.claim(id(key), now) == null,
                    key + " must not be claimed for gateway processing");
        }
        for (String key : SIMULATED_DUE) {
            var claim = claims.claim(id(key), now);
            assertNotNull(claim, key + " should remain claimable after migration");
            assertEquals("SIMULATED", claim.executionMode());
            assertEquals("PROCESSING", status(key));
        }
        for (String key : WALLET_IDS) {
            assertEquals(key.substring("wallet-".length()).toUpperCase(), status(key));
        }
        assertEquals(1, attemptCount("sim-pending"));
        assertEquals(3, attemptCount("sim-failed"));
        assertEquals(4, attemptCount("sim-processing"));

        // Flyway's normal versioned migrate is a no-op after V34; it does not rerun V34 manually.
        flyway.migrate();
        flyway.validate();
        assertEquals(latestVersion, flyway.info().current().getVersion().getVersion(),
                "a repeated migrate must keep the latest applied version");
        assertEquals(0, flyway.info().pending().length);
        assertEquals("EXHAUSTED", status("sim-pending-exhausted"));
        assertEquals("PENDING", status("wallet-pending"));
    }

    @AfterAll
    void dropDisposableUpgradeDatabase() {
        if (dataSource instanceof HikariDataSource pool) {
            pool.close();
        }
        if (upgradeDatabase != null) {
            upgradeDatabase.drop();
        }
    }

    private void assertRefund(String key, String expectedStatus, int expectedAttempts, String expectedMode) {
        assertEquals(expectedStatus, status(key));
        assertEquals(expectedAttempts, attemptCount(key));
        assertEquals(expectedMode, mode(key));
    }

    private Long id(String key) {
        return upgradeDatabase.refundIds().get(key);
    }

    private String status(String key) {
        return jdbc.queryForObject("select status from refund_transactions where id=?", String.class, id(key));
    }

    private int attemptCount(String key) {
        return jdbc.queryForObject("select attempt_count from refund_transactions where id=?",
                Integer.class, id(key));
    }

    private String mode(String key) {
        return jdbc.queryForObject("select execution_mode from refund_transactions where id=?",
                String.class, id(key));
    }

    private String failureCode(String key) {
        return jdbc.queryForObject("select failure_code from refund_transactions where id=?",
                String.class, id(key));
    }

    private String failureMessage(String key) {
        return jdbc.queryForObject("select failure_message from refund_transactions where id=?",
                String.class, id(key));
    }

    private Instant completedAt(String key) {
        return jdbc.queryForObject("select completed_at from refund_transactions where id=?",
                Timestamp.class, id(key)).toInstant();
    }

    private UUID claimToken(String key) {
        return jdbc.queryForObject("select claim_token from refund_transactions where id=?",
                UUID.class, id(key));
    }

    private Timestamp claimedAt(String key) {
        return jdbc.queryForObject("select claimed_at from refund_transactions where id=?",
                Timestamp.class, id(key));
    }

    private static synchronized UpgradeDatabase database() {
        if (upgradeDatabase == null) {
            upgradeDatabase = UpgradeDatabase.create();
        }
        return upgradeDatabase;
    }

    private record LegacyRefund(String key, String mode, String status, int attempts,
                                boolean staleClaim, String failureCode, String failureMessage) { }

    private record UpgradeDatabase(String jdbcUrl, String username, String password,
                                   String maintenanceUrl, String maintenanceUsername,
                                   String maintenancePassword, String databaseName,
                                   Map<String, Long> refundIds) {

        private static UpgradeDatabase create() {
            String sourceUrl = postgresUrl();
            String username = postgresUsername();
            String password = postgresPassword();
            String maintenanceUsername = postgresUsername();
            String maintenancePassword = postgresPassword();
            URI source = URI.create(sourceUrl.substring("jdbc:".length()));
            String authority = source.getRawAuthority();
            String query = source.getRawQuery() == null ? "" : "?" + source.getRawQuery();
            String databaseName = "hamyar_refund_v32_" + UUID.randomUUID().toString().replace("-", "");
            String maintenanceUrl = "jdbc:postgresql://" + authority + "/postgres" + query;
            String jdbcUrl = "jdbc:postgresql://" + authority + "/" + databaseName + query;
            boolean created = false;
            try {
                try (Connection connection = DriverManager.getConnection(
                        maintenanceUrl, maintenanceUsername, maintenancePassword);
                     Statement statement = connection.createStatement()) {
                    statement.execute("CREATE DATABASE \"" + databaseName + "\" OWNER \""
                            + username.replace("\"", "\"\"") + "\"");
                }
                created = true;
                Flyway v32 = Flyway.configure()
                        .dataSource(jdbcUrl, username, password)
                        .locations("classpath:db/migration")
                        .target(MigrationVersion.fromVersion("32"))
                        .load();
                v32.migrate();
                if (!"32".equals(v32.info().current().getVersion().getVersion())) {
                    throw new IllegalStateException("Disposable database did not stop at V32");
                }
                Map<String, Long> refundIds = seedV32Refunds(jdbcUrl, username, password, databaseName);
                return new UpgradeDatabase(jdbcUrl, username, password, maintenanceUrl,
                        maintenanceUsername, maintenancePassword, databaseName, refundIds);
            } catch (Exception exception) {
                if (created) {
                    dropDatabase(maintenanceUrl, maintenanceUsername, maintenancePassword, databaseName);
                }
                throw new IllegalStateException("Unable to prepare isolated V32 refund-upgrade database", exception);
            }
        }

        private static Map<String, Long> seedV32Refunds(String jdbcUrl, String username, String password,
                                                        String suffix) throws Exception {
            Map<String, Long> refundIds = new LinkedHashMap<>();
            LegacyRefund[] rows = {
                    new LegacyRefund("sim-pending", "SIMULATED", "PENDING", 0, false, null, null),
                    new LegacyRefund("sim-failed", "SIMULATED", "FAILED", 2, false,
                            "RETRYABLE_FAILURE", "retryable legacy failure"),
                    new LegacyRefund("sim-processing", "SIMULATED", "PROCESSING", 3, true, null, null),
                    new LegacyRefund("sim-succeeded", "SIMULATED", "SUCCEEDED", 4, false, null, null),
                    new LegacyRefund("sim-pending-exhausted", "SIMULATED", "PENDING", 5, false, null, null),
                    new LegacyRefund("sim-failed-exhausted", "SIMULATED", "FAILED", 7, false,
                            "LEGACY_FAILURE", "legacy failure details retained"),
                    new LegacyRefund("wallet-pending", "WALLET", "PENDING", 0, false, null, null),
                    new LegacyRefund("wallet-failed", "WALLET", "FAILED", 4, false,
                            "WALLET_LEGACY_FAILURE", "wallet failure remains internal"),
                    new LegacyRefund("wallet-processing", "WALLET", "PROCESSING", 3, true, null, null),
                    new LegacyRefund("wallet-succeeded", "WALLET", "SUCCEEDED", 1, false, null, null)
            };
            try (Connection connection = DriverManager.getConnection(jdbcUrl, username, password)) {
                connection.setAutoCommit(false);
                long patientId = insertUser(connection, "PATIENT", "refund-patient-" + suffix,
                        "1000000001");
                long doctorUserId = insertUser(connection, "DOCTOR", "refund-doctor-" + suffix,
                        "1000000002");
                long adminId = insertUser(connection, "ADMIN", "refund-admin-" + suffix,
                        "1000000003");
                execute(connection, "insert into session_types(code, display_name) values ('VIRTUAL', 'Virtual') "
                        + "on conflict (code) do nothing");
                long specialtyId = insertId(connection,
                        "insert into specialties(name) values (?) returning id", "V32 upgrade " + suffix);
                long doctorId = insertId(connection,
                        "insert into doctors(user_id, specialty_id, license_number) values (?, ?, ?) returning id",
                        doctorUserId, specialtyId, "V32-LIC-" + suffix.substring(suffix.length() - 12));
                long commissionPolicyId = insertId(connection,
                        "insert into commission_policies(version, rate, active, created_by) "
                                + "values (1, 10.00, false, ?) returning id", adminId);

                int index = 0;
                for (LegacyRefund row : rows) {
                    Instant start = Instant.parse("2035-01-01T10:00:00Z").plusSeconds(index * 86_400L);
                    Instant end = start.plusSeconds(1800);
                    long slotId = insertId(connection,
                            "insert into availability_slots(doctor_id, start_at, end_at, session_type_code, meeting_url) "
                                    + "values (?, ?, ?, 'VIRTUAL', ?) returning id",
                            doctorId, Timestamp.from(start), Timestamp.from(end),
                            "https://example.test/v32/" + index);
                    long appointmentId = insertId(connection,
                            "insert into appointments(patient_id, doctor_id, slot_id, start_at, end_at, "
                                    + "status, cancelled_at, cancelled_by_user_id, cancellation_reason, session_type_code) "
                                    + "values (?, ?, ?, ?, ?, 'CANCELLED', now(), ?, 'legacy refund fixture', 'VIRTUAL') "
                                    + "returning id",
                            patientId, doctorId, slotId, Timestamp.from(start), Timestamp.from(end), patientId);
                    long paymentId = insertId(connection,
                            "insert into payments(user_id, amount, status, gateway, paid_at, purpose, appointment_id, "
                                    + "doctor_id, commission_policy_id, commission_rate, doctor_allocation_amount, "
                                    + "hamyar_commission_amount, captured_amount, refund_reserved_amount) "
                                    + "values (?, 10000.00, 'APPROVED', 'MOCK', now(), 'APPOINTMENT', ?, ?, ?, "
                                    + "10.00, 9000.00, 1000.00, 10000.00, 4000.00) returning id",
                            patientId, appointmentId, doctorId, commissionPolicyId);
                    long cancellationId = insertId(connection,
                            "insert into appointment_cancellations(appointment_id, payment_id, actor_type, "
                                    + "actor_user_id, refundable_amount, reason) values (?, ?, 'PATIENT', ?, "
                                    + "4000.00, 'legacy refund fixture') returning id",
                            appointmentId, paymentId, patientId);
                    Instant claimedAt = row.staleClaim() ? Instant.now().minusSeconds(600) : null;
                    UUID claimToken = row.status().equals("PROCESSING") ? UUID.randomUUID() : null;
                    long refundId = insertId(connection,
                            "insert into refund_transactions(payment_id, cancellation_id, amount, idempotency_key, "
                                    + "status, execution_mode, attempt_count, next_attempt_at, claimed_at, claim_token, "
                                    + "failure_code, failure_message, completed_at) "
                                    + "values (?, ?, 4000.00, ?, ?, ?, ?, now() + interval '1 day', ?, ?, ?, ?, ?) "
                                    + "returning id",
                            paymentId, cancellationId, "V32-" + row.key(), row.status(), row.mode(), row.attempts(),
                            claimedAt == null ? null : Timestamp.from(claimedAt), claimToken,
                            row.failureCode(), row.failureMessage(), row.status().equals("SUCCEEDED")
                                    ? Timestamp.from(Instant.now()) : null);
                    refundIds.put(row.key(), refundId);
                    index++;
                }
                connection.commit();
            }
            return Map.copyOf(refundIds);
        }

        private void drop() {
            dropDatabase(maintenanceUrl, maintenanceUsername, maintenancePassword, databaseName);
        }

        private static void dropDatabase(String maintenanceUrl, String adminUsername, String adminPassword,
                                         String databaseName) {
            try (Connection connection = DriverManager.getConnection(
                    maintenanceUrl, adminUsername, adminPassword);
                 Statement statement = connection.createStatement()) {
                statement.execute("DROP DATABASE IF EXISTS \"" + databaseName + "\" WITH (FORCE)");
            } catch (Exception exception) {
                throw new IllegalStateException("Unable to drop disposable migration database", exception);
            }
        }

        private static long insertUser(Connection connection, String role, String email, String nationalId)
                throws Exception {
            return insertId(connection,
                    "insert into users(email, password_hash, full_name, national_id, role_id) "
                            + "values (?, 'test-hash', ?, ?, (select id from roles where name=?)) returning id",
                    email + "@example.test", role + " migration test", nationalId, role);
        }

        private static long insertId(Connection connection, String sql, Object... values) throws Exception {
            try (PreparedStatement statement = connection.prepareStatement(sql)) {
                for (int i = 0; i < values.length; i++) {
                    statement.setObject(i + 1, values[i]);
                }
                try (var result = statement.executeQuery()) {
                    if (!result.next()) {
                        throw new IllegalStateException("Expected an inserted identifier from test fixture SQL");
                    }
                    return result.getLong(1);
                }
            }
        }

        private static void execute(Connection connection, String sql) throws Exception {
            try (Statement statement = connection.createStatement()) {
                statement.execute(sql);
            }
        }

        private static String requiredEnvironment(String name) {
            String value = System.getenv(name);
            if (value == null || value.isBlank()) {
                throw new IllegalStateException(name + " must be configured to run PostgreSQL migration tests");
            }
            return value;
        }
    }
}
