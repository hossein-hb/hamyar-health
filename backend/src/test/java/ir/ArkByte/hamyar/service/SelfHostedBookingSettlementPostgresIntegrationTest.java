package ir.ArkByte.hamyar.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;

import java.io.IOException;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.Statement;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;

import ir.ArkByte.hamyar.appointment.api.dto.BookAppointmentRequest;
import ir.ArkByte.hamyar.appointment.api.dto.BookAppointmentResponse;
import ir.ArkByte.hamyar.appointment.domain.Appointment;
import ir.ArkByte.hamyar.appointment.domain.AppointmentStatus;
import ir.ArkByte.hamyar.appointment.domain.ConsultationType;
import ir.ArkByte.hamyar.appointment.repository.AppointmentRepository;
import ir.ArkByte.hamyar.appointment.service.AppointmentService;
import ir.ArkByte.hamyar.auth.otp.OtpService;
import ir.ArkByte.hamyar.auth.service.AccessTokenStore;
import ir.ArkByte.hamyar.common.exception.ConflictException;
import ir.ArkByte.hamyar.payment.gateway.PaymentGateway;

/**
 * Verifies booking-time Self-hosted room settlement against a real PostgreSQL database.
 * The isolated migration input excludes the untracked V43 and applies V1..V46.
 */
@SpringBootTest(webEnvironment = WebEnvironment.MOCK, properties = {
        "spring.flyway.enabled=true",
        "spring.jpa.hibernate.ddl-auto=validate",
        "spring.task.scheduling.enabled=false",
        "hamyar.payment.refund.scheduling-enabled=false",
        "hamyar.jaas.enabled=false",
        "hamyar.jitsi.enabled=true",
        "hamyar.jitsi.domain=meet.example.test",
        "hamyar.jitsi.app-id=hamyar",
        "hamyar.jitsi.app-secret=0123456789abcdef0123456789abcdef0123456789abcdef0123456789abcdef"
})
@EnabledIfEnvironmentVariable(named = "HAMYAR_PG_TEST_URL", matches = "jdbc:postgresql:.*")
@Import(SelfHostedBookingSettlementPostgresIntegrationTest.FixedClockConfig.class)
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class SelfHostedBookingSettlementPostgresIntegrationTest {

    private static final Instant NOW = Instant.parse("2035-06-01T10:00:00Z");
    private static final BigDecimal VIRTUAL_FEE = new BigDecimal("400000.00");
    private static final String ROOM_URL_PATTERN =
            "^https://meet\\.example\\.test/jitsi-[0-9a-f]{32}$";
    private static final String SCHEMA =
            "self_hosted_booking_" + UUID.randomUUID().toString().replace("-", "").substring(0, 12);
    private static final java.util.concurrent.atomic.AtomicLong START_SEQUENCE =
            new java.util.concurrent.atomic.AtomicLong();

    private static boolean prepared;
    private static String migrationDir;

    @Autowired private AppointmentService appointmentService;
    @Autowired private JdbcTemplate jdbc;
    @Autowired private EntityManager entityManager;
    @MockitoSpyBean private AppointmentRepository appointmentRepository;
    @MockitoBean private PaymentGateway paymentGateway;
    @MockitoBean private OtpService otpService;
    @MockitoBean private AccessTokenStore accessTokenStore;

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
    void cleanup() throws Exception {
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
    @DisplayName("booking settles the Self-hosted room and persists the appointment atomically")
    void bookingSettlesRoomAndPersistsAppointmentAtomically() {
        long patient = createPatient();
        long secondPatient = createPatient();
        long doctor = createDoctor();
        long slot = createSlot(doctor, "VIRTUAL", null, null);

        BookAppointmentResponse response = appointmentService.book(patient,
                new BookAppointmentRequest(doctor, slot, ConsultationType.VIRTUAL, null, null));

        assertEquals(AppointmentStatus.PENDING_PAYMENT, response.status());
        assertTrue(jdbc.queryForObject(
                "select meeting_url from availability_slots where id = ?", String.class, slot)
                .matches(ROOM_URL_PATTERN));
        assertEquals(1L, count("select count(*) from appointments where slot_id = ?", slot));
        assertEquals(0L, count("select count(*) from virtual_sessions where appointment_id = ?",
                response.id()));
        assertEquals(0L, count("select count(*) from reminders where appointment_id = ?",
                response.id()));
        assertEquals(0L, count("select count(*) from notifications where entity_id = ? "
                + "and entity_type = 'APPOINTMENT'", response.id()));

        ConflictException duplicate = assertThrows(ConflictException.class,
                () -> appointmentService.book(secondPatient,
                        new BookAppointmentRequest(doctor, slot, ConsultationType.VIRTUAL, null, null)));
        assertEquals("BIZ-002", duplicate.getCode());
        assertEquals(1L, count("select count(*) from appointments where slot_id = ?", slot));
        assertTrue(jdbc.queryForObject(
                "select meeting_url from availability_slots where id = ?", String.class, slot)
                .matches(ROOM_URL_PATTERN));
    }

    @Test
    @DisplayName("a forced appointment save failure rolls back the settled Self-hosted room")
    void appointmentSaveFailureRollsBackSettledRoom() {
        long patient = createPatient();
        long doctor = createDoctor();
        long slot = createSlot(doctor, "VIRTUAL", null, null);
        doThrow(new IllegalStateException("forced appointment save failure"))
                .when(appointmentRepository).save(any(Appointment.class));

        assertThrows(RuntimeException.class, () -> appointmentService.book(patient,
                new BookAppointmentRequest(doctor, slot, ConsultationType.VIRTUAL, null, null)));

        entityManager.clear();
        assertNull(jdbc.queryForObject(
                "select meeting_url from availability_slots where id = ?", String.class, slot));
        assertEquals(0L, count("select count(*) from appointments where slot_id = ?", slot));
    }

    @Test
    @DisplayName("concurrent bookings of one unsettled slot create one appointment and one room")
    void concurrentBookingsCreateOneAppointmentAndOneRoom() throws Exception {
        long patientA = createPatient();
        long patientB = createPatient();
        long doctor = createDoctor();
        long slot = createSlot(doctor, "VIRTUAL", null, null);
        ExecutorService pool = Executors.newFixedThreadPool(2);
        CountDownLatch gate = new CountDownLatch(1);
        try {
            Callable<Object> attemptA = () -> bookAfterGate(patientA, doctor, slot, gate);
            Callable<Object> attemptB = () -> bookAfterGate(patientB, doctor, slot, gate);
            Future<Object> futureA = pool.submit(attemptA);
            Future<Object> futureB = pool.submit(attemptB);
            gate.countDown();
            Object resultA = futureA.get(20, TimeUnit.SECONDS);
            Object resultB = futureB.get(20, TimeUnit.SECONDS);

            boolean aWon = resultA instanceof BookAppointmentResponse;
            boolean bWon = resultB instanceof BookAppointmentResponse;
            assertTrue(aWon ^ bWon, "exactly one booking must win: A=" + resultA + ", B=" + resultB);
            Object loser = aWon ? resultB : resultA;
            assertTrue(loser instanceof ConflictException,
                    "losing booking must be a conflict: " + loser);
            assertEquals("BIZ-002", ((ConflictException) loser).getCode());
            assertNotNull(aWon ? resultA : resultB);
        } finally {
            pool.shutdownNow();
            assertTrue(pool.awaitTermination(10, TimeUnit.SECONDS));
        }

        entityManager.clear();
        assertEquals(1L, count("select count(*) from appointments where slot_id = ?", slot));
        String storedUrl = jdbc.queryForObject(
                "select meeting_url from availability_slots where id = ?", String.class, slot);
        assertNotNull(storedUrl);
        assertTrue(storedUrl.matches(ROOM_URL_PATTERN), storedUrl);
    }

    @Test
    @DisplayName("booking rejects protected stored URLs without overwriting them")
    void bookingRejectsProtectedStoredUrlsWithoutOverwrite() {
        long manualPatient = createPatient();
        long jaasPatient = createPatient();
        long unknownPatient = createPatient();
        long doctor = createDoctor();
        String manualUrl = "https://clinic.example.test/room/7";
        String jaasUrl = "https://8x8.vc/test-app/hamyar-4f4910c3a94b4f6e8d1f0b2c3d4e5f60";
        String unknownUrl = "https://other.example.test/jitsi-4f4910c3a94b4f6e8d1f0b2c3d4e5f60";
        long manualSlot = createSlot(doctor, "VIRTUAL", null, manualUrl);
        long jaasSlot = createSlot(doctor, "VIRTUAL", null, jaasUrl);
        long unknownSlot = createSlot(doctor, "VIRTUAL", null, unknownUrl);

        assertProtectedBookingRejected(manualPatient, doctor, manualSlot, manualUrl);
        assertProtectedBookingRejected(jaasPatient, doctor, jaasSlot, jaasUrl);
        assertProtectedBookingRejected(unknownPatient, doctor, unknownSlot, unknownUrl);
    }

    private void assertProtectedBookingRejected(long patient, long doctor, long slot, String storedUrl) {
        ConflictException failure = assertThrows(ConflictException.class,
                () -> appointmentService.book(patient,
                        new BookAppointmentRequest(doctor, slot, ConsultationType.VIRTUAL, null, null)));
        assertEquals("BIZ-004", failure.getCode());
        assertEquals(storedUrl, jdbc.queryForObject(
                "select meeting_url from availability_slots where id = ?", String.class, slot));
        assertEquals(0L, count("select count(*) from appointments where slot_id = ?", slot));
    }

    private Object bookAfterGate(long patient, long doctor, long slot, CountDownLatch gate)
            throws InterruptedException {
        gate.await(10, TimeUnit.SECONDS);
        try {
            return appointmentService.book(patient,
                    new BookAppointmentRequest(doctor, slot, ConsultationType.VIRTUAL, null, null));
        } catch (Exception exception) {
            return exception;
        }
    }

    private long count(String sql, Object... args) {
        return jdbc.queryForObject(sql, Long.class, args);
    }

    private long createPatient() {
        String suffix = suffix();
        return jdbc.queryForObject(
                "insert into users(email, password_hash, full_name, national_id, role_id) "
                        + "values (?, 'test-hash', ?, ?, (select id from roles where name='PATIENT')) returning id",
                Long.class, "self-hosted-patient-" + suffix + "@example.test", "Self-hosted Patient",
                nationalId(suffix));
    }

    private long createDoctor() {
        String suffix = suffix();
        long userId = jdbc.queryForObject(
                "insert into users(email, password_hash, full_name, national_id, role_id) "
                        + "values (?, 'test-hash', ?, ?, (select id from roles where name='DOCTOR')) returning id",
                Long.class, "self-hosted-doctor-" + suffix + "@example.test", "Self-hosted Doctor",
                nationalId(suffix));
        long specialtyId = jdbc.queryForObject(
                "insert into specialties(name) values (?) returning id", Long.class,
                "Self-hosted Specialty " + suffix);
        long doctorId = jdbc.queryForObject(
                "insert into doctors(user_id, specialty_id, license_number) values (?, ?, ?) returning id",
                Long.class, userId, specialtyId, "SELF-HOSTED-LIC-" + suffix);
        jdbc.update("update doctors set verification_status = 'VERIFIED', verified_at = now(), "
                        + "fee_in_person = ?, fee_virtual = ?, is_accepting_bookings = true where id = ?",
                VIRTUAL_FEE, VIRTUAL_FEE, doctorId);
        ensureZeroCommissionPolicy();
        return doctorId;
    }

    private void ensureZeroCommissionPolicy() {
        var admins = jdbc.queryForList(
                "select id from users where role_id = (select id from roles where name = 'ADMIN') limit 1",
                Long.class);
        long adminId = admins.isEmpty() ? createAdmin() : admins.get(0);
        long activeZero = jdbc.queryForObject(
                "select count(*) from commission_policies where active = true and rate = 0.00", Long.class);
        if (activeZero > 0L) {
            return;
        }
        jdbc.update("update commission_policies set active = false where active = true");
        long version = jdbc.queryForObject(
                "select coalesce(max(version), 0) + 1 from commission_policies", Long.class);
        jdbc.update("insert into commission_policies(version, rate, active, created_by) "
                + "values (?, 0.00, true, ?)", version, adminId);
    }

    private long createAdmin() {
        String suffix = suffix();
        return jdbc.queryForObject(
                "insert into users(email, password_hash, full_name, national_id, role_id) "
                        + "values (?, 'test-hash', 'Room Admin', ?, "
                        + "(select id from roles where name = 'ADMIN')) returning id",
                Long.class, "room-admin-" + suffix + "@example.test", nationalId(suffix));
    }

    private long createSlot(long doctorId, String sessionType, String address, String meetingUrl) {
        Instant start = NOW.plusSeconds(2 * 86_400L + 3600L * START_SEQUENCE.getAndIncrement());
        return jdbc.queryForObject(
                "insert into availability_slots(doctor_id, start_at, end_at, session_type_code, "
                        + "location_address, meeting_url, is_open) values (?, ?, ?, ?, ?, ?, true) returning id",
                Long.class, doctorId, Timestamp.from(start), Timestamp.from(start.plusSeconds(1800)),
                sessionType, address, meetingUrl);
    }

    private static void prepare() {
        if (prepared) {
            return;
        }
        try {
            migrationDir = copyMigrationsExcludingV43();
            String url = requiredEnvironment("HAMYAR_PG_TEST_URL");
            String user = envOrDefault("HAMYAR_PG_TEST_USERNAME", "postgres");
            String password = envOrDefault("HAMYAR_PG_TEST_PASSWORD", "");
            try (Connection connection = DriverManager.getConnection(url, user, password);
                 Statement statement = connection.createStatement()) {
                statement.execute("CREATE SCHEMA " + SCHEMA);
            }
            prepared = true;
        } catch (Exception exception) {
            throw new IllegalStateException("Unable to prepare the isolated Self-hosted booking schema",
                    exception);
        }
    }

    private static String copyMigrationsExcludingV43() throws IOException {
        Path source = Path.of("src", "main", "resources", "db", "migration");
        if (!Files.isDirectory(source)) {
            throw new IllegalStateException("Migration directory not found: " + source);
        }
        Path target = Files.createTempDirectory("hamyar-self-hosted-booking-migrations-");
        try (var paths = Files.list(source)) {
            for (Path path : paths.sorted().toList()) {
                String name = path.getFileName().toString();
                if (!name.endsWith(".sql") || name.startsWith("V43__")) {
                    continue;
                }
                Files.copy(path, target.resolve(name));
            }
        }
        if (!Files.exists(target.resolve("V46__allow_unsettled_slot_meeting_url.sql"))
                || Files.exists(target.resolve("V43__jaas_doctor_call_start.sql"))) {
            throw new IllegalStateException("Unexpected isolated migration input");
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

    private static String suffix() {
        return UUID.randomUUID().toString().replace("-", "");
    }

    private static String nationalId(String suffix) {
        long value = Math.floorMod(Long.parseUnsignedLong(suffix.substring(0, 15), 16),
                9_000_000_000L) + 1_000_000_000L;
        return String.format("%010d", value);
    }

    @TestConfiguration(proxyBeanMethods = false)
    static class FixedClockConfig {
        @Bean
        @Primary
        Clock fixedClock() {
            return Clock.fixed(NOW, ZoneOffset.UTC);
        }
    }
}
