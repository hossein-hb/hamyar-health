package ir.ArkByte.hamyar.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.Statement;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import org.flywaydb.core.Flyway;
import org.flywaydb.core.api.MigrationVersion;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import ir.ArkByte.hamyar.appointment.api.dto.FallbackLinkResponse;
import ir.ArkByte.hamyar.appointment.domain.VirtualSession;
import ir.ArkByte.hamyar.appointment.domain.VirtualSessionStatus;
import ir.ArkByte.hamyar.appointment.repository.VirtualSessionRepository;
import ir.ArkByte.hamyar.common.exception.ConflictException;
import ir.ArkByte.hamyar.video.config.FallbackLinkConfig;
import ir.ArkByte.hamyar.video.service.FallbackLinkService;
import ir.ArkByte.hamyar.video.service.GoogleMeetUrlValidator;

/**
 * Verifies V45 (shared fallback link) against a real PostgreSQL database.
 *
 * <p>The untracked working-tree migration V43 is not part of the tracked migration set. This test
 * therefore builds an isolated temporary migration directory: every PostgreSQL migration on disk
 * except {@code V43__jaas_doctor_call_start.sql}, plus V45. The intended baseline (V1 to V44
 * without V43) is applied first to a fresh schema in the disposable test database, one existing
 * {@code virtual_sessions} row is seeded, and then the Spring context migrates from that baseline
 * through the current migration chain (including V45) with Hibernate schema validation. The class
 * runs only when {@code HAMYAR_PG_TEST_URL} names a disposable PostgreSQL database.</p>
 */
@DataJpaTest(properties = {
        "spring.flyway.enabled=true",
        "spring.jpa.hibernate.ddl-auto=validate"
})
@Import({FallbackLinkService.class, GoogleMeetUrlValidator.class, FallbackLinkConfig.class,
        VirtualSessionFallbackLinkPostgresIntegrationTest.FixedClockConfig.class})
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Transactional(propagation = Propagation.NOT_SUPPORTED)
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
@EnabledIfEnvironmentVariable(named = "HAMYAR_PG_TEST_URL", matches = "jdbc:postgresql:.*")
class VirtualSessionFallbackLinkPostgresIntegrationTest {

    private static final Instant START = Instant.parse("2035-06-01T10:00:00Z");
    private static final Instant END = START.plusSeconds(1800);
    private static final String MEET_URL = "https://meet.google.com/abc-defg-hij";
    private static final String SCHEMA =
            "v45_fallback_" + UUID.randomUUID().toString().replace("-", "").substring(0, 12);

    private static boolean prepared;
    private static String migrationDir;
    private static long legacySessionId;
    private static long legacyAppointmentId;

    @Autowired private JdbcTemplate jdbcTemplate;
    @Autowired private VirtualSessionRepository virtualSessionRepository;
    @Autowired private FallbackLinkService fallbackLinkService;

    @DynamicPropertySource
    static void postgresProperties(DynamicPropertyRegistry registry) {
        prepare();
        registry.add("spring.datasource.url",
                () -> withCurrentSchema(requiredEnvironment("HAMYAR_PG_TEST_URL"), SCHEMA));
        registry.add("spring.datasource.username",
                () -> envOrDefault("HAMYAR_PG_TEST_USERNAME", "postgres"));
        registry.add("spring.datasource.password",
                () -> envOrDefault("HAMYAR_PG_TEST_PASSWORD", ""));
        registry.add("spring.datasource.driver-class-name", () -> "org.postgresql.Driver");
        registry.add("spring.flyway.locations", () -> "filesystem:" + migrationDir);
        registry.add("spring.flyway.schemas", () -> SCHEMA);
        registry.add("spring.flyway.default-schema", () -> SCHEMA);
        registry.add("spring.flyway.create-schemas", () -> "false");
        registry.add("spring.jpa.properties.hibernate.default_schema", () -> SCHEMA);
    }

    @AfterAll
    void dropIsolatedSchemaAndTemporaryMigrations() throws Exception {
        if (!prepared) {
            return;
        }
        String url = requiredEnvironment("HAMYAR_PG_TEST_URL");
        try (Connection connection = DriverManager.getConnection(url,
                envOrDefault("HAMYAR_PG_TEST_USERNAME", "postgres"),
                envOrDefault("HAMYAR_PG_TEST_PASSWORD", ""));
             Statement statement = connection.createStatement()) {
            statement.execute("DROP SCHEMA IF EXISTS " + SCHEMA + " CASCADE");
        }
        deleteRecursively(Path.of(migrationDir));
    }

    @Test
    @DisplayName("V45 applies on the isolated migration input, without V43, and Hibernate validates the schema")
    void v45AppliesWithoutV43AndHibernateValidates() {
        List<String> versions = jdbcTemplate.queryForList(
                "select version from flyway_schema_history order by installed_rank", String.class);
        List<Boolean> successes = jdbcTemplate.queryForList(
                "select success from flyway_schema_history order by installed_rank", Boolean.class);

        assertTrue(versions.contains("44"),
                "the V44 baseline must be applied before V45: " + versions);
        assertTrue(versions.contains("45"),
                "V45 must be applied as part of the migration chain: " + versions);
        assertEquals(versions.indexOf("44") + 1, versions.indexOf("45"),
                "V45 must be applied immediately after the V44 baseline: " + versions);
        assertFalse(versions.contains("43"),
                "the untracked V43 must stay outside the isolated migration input: " + versions);
        assertTrue(successes.stream().allMatch(Boolean::booleanValue),
                "every applied migration must have succeeded");

        // The context starts with ddl-auto=validate, so reaching this line means Hibernate
        // validated the migrated schema. The entity manager also loads the seeded legacy row.
        VirtualSession legacy = virtualSessionRepository.findById(legacySessionId).orElseThrow();
        assertEquals(VirtualSessionStatus.SCHEDULED, legacy.getStatus());
        assertNull(legacy.getFallbackLinkUrl());
        assertNull(legacy.getFallbackLinkExpiresAt());
    }

    @Test
    @DisplayName("V45 keeps existing session rows and adds the expected PostgreSQL column types")
    void existingRowPreservedAndColumnsHaveExpectedTypes() {
        Map<String, Object> legacyRow = jdbcTemplate.queryForMap(
                "select appointment_id, status, recording_url, fallback_link_url, "
                        + "fallback_link_expires_at from virtual_sessions where id = ?",
                legacySessionId);
        assertEquals(legacyAppointmentId, ((Number) legacyRow.get("appointment_id")).longValue());
        assertEquals("SCHEDULED", legacyRow.get("status"));
        assertNull(legacyRow.get("recording_url"));
        assertNull(legacyRow.get("fallback_link_url"));
        assertNull(legacyRow.get("fallback_link_expires_at"));

        List<Map<String, Object>> columns = jdbcTemplate.queryForList("""
                select column_name, data_type, character_maximum_length
                  from information_schema.columns
                 where table_schema = ?
                   and table_name = 'virtual_sessions'
                   and column_name in ('fallback_link_url', 'fallback_link_expires_at')
                 order by column_name
                """, SCHEMA);

        assertEquals(2, columns.size());
        assertEquals("fallback_link_expires_at", columns.get(0).get("column_name"));
        assertEquals("timestamp with time zone", columns.get(0).get("data_type"));
        assertEquals("fallback_link_url", columns.get(1).get("column_name"));
        assertEquals("character varying", columns.get(1).get("data_type"));
        assertEquals(500, ((Number) columns.get(1).get("character_maximum_length")).intValue());
    }

    @Test
    @DisplayName("the V45 pair and URL-shape constraints exist and are enforced by PostgreSQL")
    void constraintsExistAndAreEnforced() {
        List<String> constraints = jdbcTemplate.queryForList("""
                select con.conname
                  from pg_constraint con
                  join pg_class cls on cls.oid = con.conrelid
                  join pg_namespace ns on ns.oid = cls.relnamespace
                 where ns.nspname = ?
                   and cls.relname = 'virtual_sessions'
                   and con.conname in ('ck_vsessions_fallback_link_pair',
                                       'ck_vsessions_fallback_link_url')
                 order by con.conname
                """, String.class, SCHEMA);

        assertEquals(List.of("ck_vsessions_fallback_link_pair", "ck_vsessions_fallback_link_url"),
                constraints);

        Fixture fixture = insertFixture(jdbcTemplate);
        Instant expiresAt = END.plusSeconds(600);

        assertThrows(DataAccessException.class, () -> jdbcTemplate.update(
                "update virtual_sessions set fallback_link_url = ? where id = ?",
                MEET_URL, fixture.sessionId()),
                "a URL without an expiration must be rejected");
        assertThrows(DataAccessException.class, () -> jdbcTemplate.update(
                "update virtual_sessions set fallback_link_expires_at = ? where id = ?",
                Timestamp.from(expiresAt), fixture.sessionId()),
                "an expiration without a URL must be rejected");
        assertThrows(DataAccessException.class, () -> jdbcTemplate.update(
                "update virtual_sessions set fallback_link_url = ?, fallback_link_expires_at = ? "
                        + "where id = ?",
                "http://meet.google.com/abc-defg-hij", Timestamp.from(expiresAt),
                fixture.sessionId()),
                "a non-https URL must be rejected by the shape constraint");

        assertEquals(1, jdbcTemplate.update(
                "update virtual_sessions set fallback_link_url = ?, fallback_link_expires_at = ? "
                        + "where id = ?",
                MEET_URL, Timestamp.from(expiresAt), fixture.sessionId()));

        Map<String, Object> stored = jdbcTemplate.queryForMap(
                "select fallback_link_url, fallback_link_expires_at from virtual_sessions where id = ?",
                fixture.sessionId());
        assertEquals(MEET_URL, stored.get("fallback_link_url"));
        assertEquals(expiresAt, ((Timestamp) stored.get("fallback_link_expires_at")).toInstant());
    }

    @Test
    @DisplayName("both fallback fields persist and reload through the JPA repository on PostgreSQL")
    void bothFieldsPersistAndReloadThroughRepository() {
        Fixture fixture = insertFixture(jdbcTemplate);
        Instant expiresAt = END.plusSeconds(600);

        VirtualSession session = virtualSessionRepository.findById(fixture.sessionId()).orElseThrow();
        assertNull(session.getFallbackLinkUrl());
        assertNull(session.getFallbackLinkExpiresAt());

        session.setFallbackLinkUrl(MEET_URL);
        session.setFallbackLinkExpiresAt(expiresAt);
        virtualSessionRepository.saveAndFlush(session);

        VirtualSession reloaded = virtualSessionRepository.findById(fixture.sessionId()).orElseThrow();
        assertEquals(MEET_URL, reloaded.getFallbackLinkUrl());
        assertEquals(expiresAt, reloaded.getFallbackLinkExpiresAt());
        assertEquals(VirtualSessionStatus.SCHEDULED, reloaded.getStatus());
        assertEquals(fixture.appointmentId(), reloaded.getAppointment().getId());
    }

    @Test
    @DisplayName("concurrent different submissions: exactly one wins under row locks and the pair matches")
    void concurrentDifferentSubmissionsFirstWriteWins() throws Exception {
        Fixture fixture = insertFixture(jdbcTemplate);
        String urlA = "https://meet.google.com/aaa-bbbb-ccc";
        String urlB = "https://meet.google.com/xxx-yyyy-zzz";

        ExecutorService pool = Executors.newFixedThreadPool(2);
        CountDownLatch gate = new CountDownLatch(1);
        try {
            Callable<Object> taskA = () -> {
                gate.await();
                try {
                    return fallbackLinkService.submitFallbackLink(
                            fixture.appointmentId(), fixture.doctorUserId(), urlA);
                } catch (Exception exception) {
                    return exception;
                }
            };
            Callable<Object> taskB = () -> {
                gate.await();
                try {
                    return fallbackLinkService.submitFallbackLink(
                            fixture.appointmentId(), fixture.doctorUserId(), urlB);
                } catch (Exception exception) {
                    return exception;
                }
            };
            Future<Object> futureA = pool.submit(taskA);
            Future<Object> futureB = pool.submit(taskB);
            gate.countDown();
            Object resultA = futureA.get(20, TimeUnit.SECONDS);
            Object resultB = futureB.get(20, TimeUnit.SECONDS);

            boolean aWon = resultA instanceof FallbackLinkResponse;
            boolean bWon = resultB instanceof FallbackLinkResponse;
            assertTrue(aWon ^ bWon, "exactly one submission may win: A=" + resultA
                    + ", B=" + resultB);
            Object loser = aWon ? resultB : resultA;
            assertTrue(loser instanceof ConflictException,
                    "the losing submission must be a conflict: " + loser);
            assertEquals("BIZ-004", ((ConflictException) loser).getCode());
            FallbackLinkResponse winner = (FallbackLinkResponse) (aWon ? resultA : resultB);

            Map<String, Object> stored = jdbcTemplate.queryForMap(
                    "select fallback_link_url, fallback_link_expires_at from virtual_sessions "
                            + "where id = ?", fixture.sessionId());
            Instant expectedExpiry = END.plusSeconds(600);
            assertEquals(winner.url(), stored.get("fallback_link_url"));
            assertEquals(expectedExpiry,
                    ((Timestamp) stored.get("fallback_link_expires_at")).toInstant());
            assertEquals(expectedExpiry, winner.expiresAt());
        } finally {
            pool.shutdownNow();
        }
    }

    @Test
    @DisplayName("concurrent identical submissions are idempotent and store one consistent pair")
    void concurrentIdenticalSubmissionsAreIdempotent() throws Exception {
        Fixture fixture = insertFixture(jdbcTemplate);

        ExecutorService pool = Executors.newFixedThreadPool(2);
        CountDownLatch gate = new CountDownLatch(1);
        try {
            Callable<FallbackLinkResponse> task = () -> {
                gate.await();
                return fallbackLinkService.submitFallbackLink(
                        fixture.appointmentId(), fixture.doctorUserId(), MEET_URL);
            };
            Future<FallbackLinkResponse> futureA = pool.submit(task);
            Future<FallbackLinkResponse> futureB = pool.submit(task);
            gate.countDown();
            FallbackLinkResponse responseA = futureA.get(20, TimeUnit.SECONDS);
            FallbackLinkResponse responseB = futureB.get(20, TimeUnit.SECONDS);

            Instant expectedExpiry = END.plusSeconds(600);
            assertEquals(new FallbackLinkResponse(
                    fixture.appointmentId(), MEET_URL, expectedExpiry), responseA);
            assertEquals(responseA, responseB);

            Map<String, Object> stored = jdbcTemplate.queryForMap(
                    "select fallback_link_url, fallback_link_expires_at from virtual_sessions "
                            + "where id = ?", fixture.sessionId());
            assertEquals(MEET_URL, stored.get("fallback_link_url"));
            assertEquals(expectedExpiry,
                    ((Timestamp) stored.get("fallback_link_expires_at")).toInstant());
        } finally {
            pool.shutdownNow();
        }
    }

    // ---------------------------------------------------------------------------------------------
    // isolated setup
    // ---------------------------------------------------------------------------------------------

    private static synchronized void prepare() {
        if (prepared) {
            return;
        }
        try {
            migrationDir = copyTrackedMigrationsExcludingV43();
            String url = requiredEnvironment("HAMYAR_PG_TEST_URL");
            String user = envOrDefault("HAMYAR_PG_TEST_USERNAME", "postgres");
            String password = envOrDefault("HAMYAR_PG_TEST_PASSWORD", "");

            try (Connection connection = DriverManager.getConnection(url, user, password);
                 Statement statement = connection.createStatement()) {
                statement.execute("CREATE SCHEMA " + SCHEMA);
            }

            Flyway baseline = Flyway.configure()
                    .dataSource(withCurrentSchema(url, SCHEMA), user, password)
                    .locations("filesystem:" + migrationDir)
                    .schemas(SCHEMA)
                    .defaultSchema(SCHEMA)
                    .createSchemas(false)
                    .target(MigrationVersion.fromVersion("44"))
                    .load();
            baseline.migrate();

            JdbcTemplate seedJdbc = new JdbcTemplate(
                    new DriverManagerDataSource(withCurrentSchema(url, SCHEMA), user, password));
            Fixture legacy = insertFixture(seedJdbc);
            legacySessionId = legacy.sessionId();
            legacyAppointmentId = legacy.appointmentId();
            prepared = true;
        } catch (Exception exception) {
            throw new IllegalStateException("Unable to prepare the isolated V45 PostgreSQL schema",
                    exception);
        }
    }

    /**
     * Copies the migration files from the working tree, except the untracked V43 file, into a
     * temporary directory that Flyway reads with a {@code filesystem:} location.
     */
    private static String copyTrackedMigrationsExcludingV43() throws IOException {
        Path source = Path.of("src", "main", "resources", "db", "migration");
        if (!Files.isDirectory(source)) {
            throw new IllegalStateException("Migration directory not found: " + source);
        }
        Path target = Files.createTempDirectory("hamyar-v45-migrations-");
        int copied = 0;
        try (var paths = Files.list(source)) {
            for (Path path : paths.sorted().toList()) {
                String name = path.getFileName().toString();
                if (!name.endsWith(".sql") || name.startsWith("V43__")) {
                    continue;
                }
                Files.copy(path, target.resolve(name));
                copied++;
            }
        }
        if (!Files.exists(target.resolve("V45__virtual_session_fallback_link.sql"))
                || filesContainVersion(target, "V43")) {
            throw new IllegalStateException("The isolated migration directory is not as expected");
        }
        if (copied == 0) {
            throw new IllegalStateException("No migrations were copied for the isolated test");
        }
        return target.toString();
    }

    private static boolean filesContainVersion(Path directory, String versionPrefix) throws IOException {
        try (var paths = Files.list(directory)) {
            return paths.anyMatch(path ->
                    path.getFileName().toString().startsWith(versionPrefix + "__"));
        }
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

    // ---------------------------------------------------------------------------------------------
    // fixtures
    // ---------------------------------------------------------------------------------------------

    private static Fixture insertFixture(JdbcTemplate jdbc) {
        String suffix = UUID.randomUUID().toString().replace("-", "");
        long patientId = jdbc.queryForObject(
                "insert into users(email, password_hash, full_name, national_id, role_id) "
                        + "values (?, 'test-hash', ?, ?, (select id from roles where name='PATIENT')) "
                        + "returning id",
                Long.class, "fallback-patient-" + suffix + "@example.test", "Fallback Patient",
                nationalId(suffix, "PATIENT"));
        long doctorUserId = jdbc.queryForObject(
                "insert into users(email, password_hash, full_name, national_id, role_id) "
                        + "values (?, 'test-hash', ?, ?, (select id from roles where name='DOCTOR')) "
                        + "returning id",
                Long.class, "fallback-doctor-" + suffix + "@example.test", "Fallback Doctor",
                nationalId(suffix, "DOCTOR"));
        long specialtyId = jdbc.queryForObject(
                "insert into specialties(name) values (?) returning id",
                Long.class, "Fallback Specialty " + suffix);
        long doctorId = jdbc.queryForObject(
                "insert into doctors(user_id, specialty_id, license_number) values (?, ?, ?) returning id",
                Long.class, doctorUserId, specialtyId, "FALLBACK-LIC-" + suffix);
        long slotId = jdbc.queryForObject(
                "insert into availability_slots(doctor_id, start_at, end_at, session_type_code, "
                        + "meeting_url, is_open) values (?, ?, ?, 'VIRTUAL', ?, true) returning id",
                Long.class, doctorId, Timestamp.from(START), Timestamp.from(END),
                "https://example.test/fallback/" + suffix);
        long appointmentId = jdbc.queryForObject(
                "insert into appointments(patient_id, doctor_id, slot_id, start_at, end_at, status, "
                        + "session_type_code) values (?, ?, ?, ?, ?, 'CONFIRMED', 'VIRTUAL') returning id",
                Long.class, patientId, doctorId, slotId, Timestamp.from(START), Timestamp.from(END));
        long sessionId = jdbc.queryForObject(
                "insert into virtual_sessions(appointment_id, status) values (?, 'SCHEDULED') "
                        + "returning id",
                Long.class, appointmentId);
        return new Fixture(appointmentId, sessionId, doctorUserId, patientId);
    }

    private static String nationalId(String suffix, String role) {
        long value = Math.floorMod(
                Long.parseUnsignedLong(suffix.substring(0, 15), 16) + role.hashCode(),
                9_000_000_000L) + 1_000_000_000L;
        return String.format("%010d", value);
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

    private record Fixture(long appointmentId, long sessionId, long doctorUserId, long patientId) { }

    /** Fixed clock before the appointment start and expiration so both submissions are unexpired. */
    @TestConfiguration(proxyBeanMethods = false)
    static class FixedClockConfig {
        @Bean
        Clock clock() {
            return Clock.fixed(Instant.parse("2035-06-01T09:00:00Z"), ZoneOffset.UTC);
        }
    }
}
