package ir.ArkByte.hamyar.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.Statement;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.flywaydb.core.Flyway;
import org.flywaydb.core.api.MigrationVersion;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

/**
 * Verifies V50 (doctor-owned address list: doctor_id, is_primary backfill, indexes) against a real
 * PostgreSQL database. V1..V49 are applied first, a doctor with a linked legacy address is seeded,
 * and V50 is then applied on top.
 */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
@EnabledIfEnvironmentVariable(named = "HAMYAR_PG_TEST_URL", matches = "jdbc:postgresql:.*")
class DoctorAddressMigrationPostgresIntegrationTest {

    private static final String SCHEMA =
            "v50_doctor_addresses_" + UUID.randomUUID().toString().replace("-", "").substring(0, 12);

    private String migrationDir;
    private String url;
    private String user;
    private String password;
    private JdbcTemplate jdbc;
    private long doctorId;
    private long addressId;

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
                .target(MigrationVersion.fromVersion("49"))
                .load();
        baseline.migrate();

        addressId = jdbc.queryForObject(
                "insert into addresses(address_line) values ('Legacy clinic') returning id",
                Long.class);
        doctorId = insertDoctor();
        jdbc.update("update doctors set address_id = ? where id = ?", addressId, doctorId);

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
    @DisplayName("V50 backfills doctor_id and is_primary from the legacy doctors.address_id link")
    void migrationBackfillsOwnerAndPrimary() {
        List<String> versions = jdbc.queryForList(
                "select version from flyway_schema_history order by installed_rank", String.class);
        assertTrue(versions.contains("50"), "V50 must be applied: " + versions);

        Map<String, Object> row = jdbc.queryForMap(
                "select doctor_id, label, phone, is_primary from addresses where id = ?", addressId);
        assertEquals(doctorId, ((Number) row.get("doctor_id")).longValue());
        assertEquals(Boolean.TRUE, row.get("is_primary"));
        assertEquals(null, row.get("label"));
        assertEquals(null, row.get("phone"));

        String nullable = jdbc.queryForObject(
                "select is_nullable from information_schema.columns "
                        + "where lower(table_name) = 'addresses' and lower(column_name) = 'doctor_id' "
                        + "and table_schema = current_schema()", String.class);
        assertEquals("NO", nullable);

        Integer doctorIndex = jdbc.queryForObject("""
                select count(*) from pg_indexes
                 where schemaname = current_schema()
                   and tablename = 'addresses'
                   and indexname = 'ix_addresses_doctor'
                """, Integer.class);
        assertEquals(1, doctorIndex);

        Integer primaryIndex = jdbc.queryForObject("""
                select count(*) from pg_indexes
                 where schemaname = current_schema()
                   and tablename = 'addresses'
                   and indexname = 'uq_addresses_one_primary'
                """, Integer.class);
        assertEquals(1, primaryIndex);
    }

    private long insertDoctor() {
        String suffix = UUID.randomUUID().toString().replace("-", "");
        long userId = jdbc.queryForObject(
                "insert into users(email, password_hash, full_name, national_id, role_id) "
                        + "values (?, 'test-hash', ?, ?, (select id from roles where name='DOCTOR')) returning id",
                Long.class, "v50-doctor-" + suffix + "@example.test", "V50 Doctor",
                nationalId(suffix));
        long specialtyId = jdbc.queryForObject(
                "insert into specialties(name) values (?) returning id", Long.class,
                "V50 Specialty " + suffix);
        return jdbc.queryForObject(
                "insert into doctors(user_id, specialty_id, license_number) values (?, ?, ?) returning id",
                Long.class, userId, specialtyId, "V50-LIC-" + suffix);
    }

    private static String copyMigrationsExcludingV43() throws IOException {
        Path source = Path.of("src", "main", "resources", "db", "migration");
        if (!Files.isDirectory(source)) {
            throw new IllegalStateException("Migration directory not found: " + source);
        }
        Path target = Files.createTempDirectory("hamyar-v50-migration-test-");
        try (var paths = Files.list(source)) {
            for (Path path : paths.sorted().toList()) {
                String name = path.getFileName().toString();
                if (!name.endsWith(".sql") || name.startsWith("V43__")) {
                    continue;
                }
                Files.copy(path, target.resolve(name));
            }
        }
        if (!Files.exists(target.resolve("V50__doctor_addresses.sql"))) {
            throw new IllegalStateException("Expected V50 in the isolated migration input");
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
