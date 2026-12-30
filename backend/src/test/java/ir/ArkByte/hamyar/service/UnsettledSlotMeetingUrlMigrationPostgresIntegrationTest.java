package ir.ArkByte.hamyar.service;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.Statement;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicLong;

import org.flywaydb.core.Flyway;
import org.flywaydb.core.api.MigrationVersion;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.ConnectionCallback;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

/**
 * Verifies V46 (nullable meeting_url for unsettled VIRTUAL and BOTH slots) against a real
 * PostgreSQL database. The untracked V43 is excluded from the isolated migration input; V1..V45
 * are applied first, existing rows are seeded, and V46 is then applied on top.
 */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
@EnabledIfEnvironmentVariable(named = "HAMYAR_PG_TEST_URL", matches = "jdbc:postgresql:.*")
class UnsettledSlotMeetingUrlMigrationPostgresIntegrationTest {

    private static final String SCHEMA =
            "v46_unsettled_" + UUID.randomUUID().toString().replace("-", "").substring(0, 12);
    private static final Instant BASE_START = Instant.parse("2035-06-01T10:00:00Z");
    private static final AtomicLong START_SEQUENCE = new AtomicLong();

    private String migrationDir;
    private String url;
    private String user;
    private String password;
    private JdbcTemplate jdbc;
    private long doctorId;
    private long virtualRowId;
    private long bothRowId;
    private long inPersonRowId;
    private String virtualUrl;
    private String bothUrl;

    @BeforeAll
    void prepare() throws Exception {
        url = requiredEnvironment("HAMYAR_PG_TEST_URL");
        user = envOrDefault("HAMYAR_PG_TEST_USERNAME", "postgres");
        password = envOrDefault("HAMYAR_PG_TEST_PASSWORD", "");
        migrationDir = copyMigrationsExcludingV43();
        try (Connection connection = DriverManager.getConnection(url, user, password);
             Statement statement = connection.createStatement()) {
            statement.execute("CREATE SCHEMA " + SCHEMA);
        }
        jdbc = new JdbcTemplate(new DriverManagerDataSource(withCurrentSchema(url, SCHEMA), user, password));
        Flyway baseline = Flyway.configure()
                .dataSource(withCurrentSchema(url, SCHEMA), user, password)
                .locations("filesystem:" + migrationDir)
                .schemas(SCHEMA)
                .defaultSchema(SCHEMA)
                .createSchemas(false)
                .target(MigrationVersion.fromVersion("45"))
                .load();
        baseline.migrate();

        doctorId = insertDoctor();
        virtualUrl = "https://meet.example.test/jitsi-11111111111111111111111111111111";
        bothUrl = "https://clinic.example.test/room/existing";
        virtualRowId = insertSlot("VIRTUAL", null, virtualUrl);
        bothRowId = insertSlot("BOTH", "Existing clinic", bothUrl);
        inPersonRowId = insertSlot("IN_PERSON", "Existing in-person clinic", null);

        Flyway upgrade = Flyway.configure()
                .dataSource(withCurrentSchema(url, SCHEMA), user, password)
                .locations("filesystem:" + migrationDir)
                .schemas(SCHEMA)
                .defaultSchema(SCHEMA)
                .createSchemas(false)
                .load();
        upgrade.migrate();
    }

    @AfterAll
    void cleanup() throws Exception {
        if (migrationDir == null) {
            return;
        }
        try (Connection connection = DriverManager.getConnection(url, user, password);
             Statement statement = connection.createStatement()) {
            statement.execute("DROP SCHEMA IF EXISTS " + SCHEMA + " CASCADE");
        }
        deleteRecursively(Path.of(migrationDir));
    }

    @Test
    @DisplayName("V46 applies successfully after V45 and preserves every existing slot row")
    void migrationAppliesAndPreservesExistingRows() {
        List<String> versions = jdbc.queryForList(
                "select version from flyway_schema_history order by installed_rank", String.class);
        List<Boolean> successes = jdbc.queryForList(
                "select success from flyway_schema_history order by installed_rank", Boolean.class);

        assertTrue(versions.contains("45"), "V45 must be applied before V46: " + versions);
        assertTrue(versions.contains("46"), "V46 must be applied as part of the migration chain: " + versions);
        assertEquals(versions.indexOf("45") + 1, versions.indexOf("46"),
                "V46 must be applied immediately after V45: " + versions);
        assertFalse(versions.contains("43"), "V43 must stay outside the isolated migration input");
        assertTrue(successes.stream().allMatch(Boolean::booleanValue));

        Map<String, Object> virtualRow = jdbc.queryForMap(
                "select session_type_code, location_address, meeting_url from availability_slots "
                        + "where id = ?", virtualRowId);
        assertEquals("VIRTUAL", virtualRow.get("session_type_code"));
        assertNull(virtualRow.get("location_address"));
        assertEquals(virtualUrl, virtualRow.get("meeting_url"));

        Map<String, Object> bothRow = jdbc.queryForMap(
                "select session_type_code, location_address, meeting_url from availability_slots "
                        + "where id = ?", bothRowId);
        assertEquals("BOTH", bothRow.get("session_type_code"));
        assertEquals("Existing clinic", bothRow.get("location_address"));
        assertEquals(bothUrl, bothRow.get("meeting_url"));

        Map<String, Object> inPersonRow = jdbc.queryForMap(
                "select session_type_code, location_address, meeting_url from availability_slots "
                        + "where id = ?", inPersonRowId);
        assertEquals("IN_PERSON", inPersonRow.get("session_type_code"));
        assertEquals("Existing in-person clinic", inPersonRow.get("location_address"));
        assertNull(inPersonRow.get("meeting_url"));
    }

    @Test
    @DisplayName("V46 allows null URLs for VIRTUAL and BOTH while preserving all other constraints")
    void constraintAllowsUnsettledVirtualAndBothWithoutWeakeningValidation() {
        assertDoesNotThrow(() -> insertSlot("VIRTUAL", null, null));
        assertDoesNotThrow(() -> insertSlot("BOTH", "Clinic address", null));
        assertDoesNotThrow(() -> insertSlot("VIRTUAL", null,
                "https://meet.example.test/jitsi-22222222222222222222222222222222"));
        assertDoesNotThrow(() -> insertSlot("IN_PERSON", "In-person clinic", null));

        assertThrows(DataAccessException.class, () -> insertSlot("VIRTUAL", null,
                "http://meet.example.test/jitsi-22222222222222222222222222222222"),
                "VIRTUAL still rejects non-HTTPS meeting URLs");
        assertThrows(DataAccessException.class, () -> insertSlot("BOTH", "Clinic address",
                "https://clinic.example.test/room/1 with space"),
                "BOTH still rejects malformed meeting URLs");
        assertThrows(DataAccessException.class, () -> insertSlot("VIRTUAL", "Unexpected address", null),
                "VIRTUAL still requires a NULL location_address");
        assertThrows(DataAccessException.class, () -> insertSlot("BOTH", null, null),
                "BOTH still requires a location_address");
        assertThrows(DataAccessException.class, () -> insertSlot("BOTH", "   ", null),
                "BOTH still rejects a blank location_address");
        assertThrows(DataAccessException.class, () -> insertSlot("IN_PERSON", "Clinic address",
                "https://clinic.example.test/room/1"),
                "IN_PERSON still requires a NULL meeting_url");
        assertThrows(DataAccessException.class, () -> insertSlot("IN_PERSON", null, null),
                "IN_PERSON still requires a location_address");
        assertThrows(DataAccessException.class, () -> insertSlot("IN_PERSON", "   ", null),
                "IN_PERSON still rejects a blank location_address");
    }

    private long insertDoctor() {
        String suffix = UUID.randomUUID().toString().replace("-", "");
        long userId = jdbc.queryForObject(
                "insert into users(email, password_hash, full_name, national_id, role_id) "
                        + "values (?, 'test-hash', ?, ?, (select id from roles where name='DOCTOR')) returning id",
                Long.class, "v46-doctor-" + suffix + "@example.test", "V46 Doctor",
                nationalId(suffix));
        long specialtyId = jdbc.queryForObject(
                "insert into specialties(name) values (?) returning id", Long.class,
                "V46 Specialty " + suffix);
        return jdbc.queryForObject(
                "insert into doctors(user_id, specialty_id, license_number) values (?, ?, ?) returning id",
                Long.class, userId, specialtyId, "V46-LIC-" + suffix);
    }

    private long insertSlot(String sessionType, String address, String meetingUrl) {
        Instant start = BASE_START.plusSeconds(3600 * START_SEQUENCE.getAndIncrement());
        String sql = "insert into availability_slots(doctor_id, start_at, end_at, session_type_code, "
                + "location_address, meeting_url, is_open) values (?, ?, ?, ?, ?, ?, true) returning id";
        return jdbc.execute((ConnectionCallback<Long>) connection -> {
            try (PreparedStatement statement = connection.prepareStatement(sql)) {
                statement.setLong(1, doctorId);
                statement.setTimestamp(2, Timestamp.from(start));
                statement.setTimestamp(3, Timestamp.from(start.plusSeconds(1800)));
                statement.setString(4, sessionType);
                statement.setString(5, address);
                statement.setString(6, meetingUrl);
                try (ResultSet result = statement.executeQuery()) {
                    result.next();
                    return result.getLong(1);
                }
            }
        });
    }

    private static String copyMigrationsExcludingV43() throws IOException {
        Path source = Path.of("src", "main", "resources", "db", "migration");
        if (!Files.isDirectory(source)) {
            throw new IllegalStateException("Migration directory not found: " + source);
        }
        Path target = Files.createTempDirectory("hamyar-v46-migration-test-");
        try (var paths = Files.list(source)) {
            for (Path path : paths.sorted().toList()) {
                String name = path.getFileName().toString();
                if (!name.endsWith(".sql") || name.startsWith("V43__")) {
                    continue;
                }
                Files.copy(path, target.resolve(name));
            }
        }
        if (!Files.exists(target.resolve("V45__virtual_session_fallback_link.sql"))
                || !Files.exists(target.resolve("V46__allow_unsettled_slot_meeting_url.sql"))) {
            throw new IllegalStateException("Expected V45 and V46 in the isolated migration input");
        }
        return target.toString();
    }

    private static void deleteRecursively(Path directory) throws IOException {
        if (directory == null || !Files.exists(directory)) {
            return;
        }
        try (var paths = Files.walk(directory)) {
            for (Path path : paths.sorted(java.util.Comparator.reverseOrder()).toList()) {
                Files.deleteIfExists(path);
            }
        }
    }

    private static String withCurrentSchema(String url, String schema) {
        return url + (url.contains("?") ? "&" : "?") + "currentSchema=" + schema;
    }

    private static String requiredEnvironment(String name) {
        String value = System.getenv(name);
        if (value == null || value.isBlank()) {
            throw new IllegalStateException(name + " must be configured for PostgreSQL tests");
        }
        return value;
    }

    private static String envOrDefault(String name, String fallback) {
        String value = System.getenv(name);
        return value == null || value.isBlank() ? fallback : value;
    }

    private static String nationalId(String suffix) {
        long value = Math.floorMod(
                Long.parseUnsignedLong(suffix.substring(0, 15), 16), 9_000_000_000L)
                + 1_000_000_000L;
        return String.format("%010d", value);
    }
}
