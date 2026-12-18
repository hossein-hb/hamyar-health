package ir.ArkByte.hamyar.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;

import javax.sql.DataSource;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import ir.ArkByte.hamyar.appointment.service.MedicalDocumentService;
import ir.ArkByte.hamyar.appointment.service.MedicalDocumentService.DownloadedFile;
import ir.ArkByte.hamyar.appointment.service.MedicalDocumentStorage;
import ir.ArkByte.hamyar.auth.otp.OtpService;
import ir.ArkByte.hamyar.auth.service.AccessTokenStore;
import ir.ArkByte.hamyar.common.exception.BusinessRuleViolationException;
import ir.ArkByte.hamyar.payment.gateway.PaymentGateway;

/**
 * Real PostgreSQL coverage for the medical document upload quota.
 *
 * <p>Runs only when {@code HAMYAR_PG_TEST_URL} points at a PostgreSQL database. The concurrency
 * test uses independent committed transactions and READ COMMITTED isolation, holds the
 * appointment row lock from a separate connection, and proves that racing uploads serialize on
 * that lock and stop at the configured quota.</p>
 */
@SpringBootTest(webEnvironment = WebEnvironment.MOCK, properties = {
        "spring.flyway.enabled=true",
        "spring.jpa.hibernate.ddl-auto=validate",
        "spring.task.scheduling.enabled=false",
        "hamyar.payment.refund.scheduling-enabled=false",
        "spring.datasource.hikari.maximum-pool-size=10",
        "hamyar.documents.max-per-appointment=3"
})
@EnabledIfEnvironmentVariable(named = "HAMYAR_PG_TEST_URL", matches = "jdbc:postgresql:.*")
@Import(MedicalDocumentPostgresIntegrationTest.FixedClockConfig.class)
class MedicalDocumentPostgresIntegrationTest {

    private static final Instant NOW = Instant.parse("2035-06-01T10:00:00Z");
    private static final int QUOTA = 3;
    private static final int WORKERS = 5;
    private static final byte[] PDF = """
            %PDF-1.4
            1 0 obj
            << /Type /Catalog >>
            endobj
            xref
            0 1
            trailer
            << /Size 1 >>
            startxref
            0
            %%EOF
            """.getBytes(StandardCharsets.US_ASCII);
    private static final Path STORAGE_DIR = createStorageDir();

    @DynamicPropertySource
    static void postgresProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", () -> System.getenv("HAMYAR_PG_TEST_URL"));
        registry.add("spring.datasource.username", () -> env("HAMYAR_PG_TEST_USERNAME", "postgres"));
        registry.add("spring.datasource.password", () -> env("HAMYAR_PG_TEST_PASSWORD", ""));
        registry.add("spring.datasource.driver-class-name", () -> "org.postgresql.Driver");
        registry.add("hamyar.documents.storage-dir", STORAGE_DIR::toString);
    }

    @Autowired private MedicalDocumentService documentService;
    @Autowired private MedicalDocumentStorage storage;
    @Autowired private JdbcTemplate jdbc;
    @Autowired private DataSource dataSource;
    @Autowired private PlatformTransactionManager transactionManager;

    @MockitoBean private PaymentGateway paymentGateway;
    @MockitoBean private OtpService otpService;
    @MockitoBean private AccessTokenStore accessTokenStore;

    @TestConfiguration
    static class FixedClockConfig {
        @Bean
        @Primary
        Clock fixedClock() {
            return Clock.fixed(NOW, ZoneOffset.UTC);
        }
    }

    @AfterAll
    static void cleanUpStorage() throws IOException {
        if (Files.exists(STORAGE_DIR)) {
            try (var paths = Files.walk(STORAGE_DIR)) {
                for (Path path : paths.sorted(java.util.Comparator.reverseOrder()).toList()) {
                    Files.deleteIfExists(path);
                }
            }
        }
    }

    @Test
    @DisplayName("concurrent uploads under PostgreSQL READ COMMITTED cannot exceed the appointment quota")
    void concurrentUploadsRespectQuotaUnderReadCommitted() throws Exception {
        Fixture fixture = fixture();
        ExecutorService executor = Executors.newFixedThreadPool(WORKERS);
        CountDownLatch allStarted = new CountDownLatch(WORKERS);
        Set<Integer> backendPids = ConcurrentHashMap.newKeySet();
        List<Future<Boolean>> futures = new ArrayList<>();

        try (Connection blocker = dataSource.getConnection()) {
            blocker.setAutoCommit(false);
            try (PreparedStatement lock = blocker.prepareStatement(
                    "select id from appointments where id = ? for update")) {
                lock.setLong(1, fixture.appointmentId());
                try (var rows = lock.executeQuery()) {
                    assertTrue(rows.next(), "fixture appointment must exist");
                }
            }

            TransactionTemplate transaction = new TransactionTemplate(transactionManager);
            for (int i = 0; i < WORKERS; i++) {
                int index = i;
                futures.add(executor.submit(() -> {
                    try {
                        transaction.executeWithoutResult(status -> {
                            Integer pid = jdbc.queryForObject("select pg_backend_pid()", Integer.class);
                            backendPids.add(pid);
                            String isolation = jdbc.queryForObject(
                                    "select current_setting('transaction_isolation')", String.class);
                            assertEquals("read committed", isolation,
                                    "workers must race under PostgreSQL READ COMMITTED");
                            allStarted.countDown();
                            documentService.upload(fixture.patientId(), fixture.appointmentId(),
                                    new MockMultipartFile("file", "doc-" + index + ".pdf",
                                            "application/pdf", PDF));
                        });
                        return true;
                    } catch (BusinessRuleViolationException quotaRejected) {
                        return false;
                    }
                }));
            }

            assertTrue(allStarted.await(20, TimeUnit.SECONDS),
                    "all upload workers must start their own transaction");
            awaitBlockedOnAppointmentLock(backendPids, WORKERS);
            for (Future<Boolean> future : futures) {
                assertFalse(future.isDone(),
                        "uploads must not pass the appointment lock while another transaction holds it");
            }

            blocker.rollback();
            List<Boolean> outcomes = new ArrayList<>();
            for (Future<Boolean> future : futures) {
                outcomes.add(future.get(45, TimeUnit.SECONDS));
            }
            assertEquals(QUOTA, outcomes.stream().filter(Boolean::booleanValue).count(),
                    "exactly the quota must succeed: " + outcomes);
            assertEquals(WORKERS - QUOTA,
                    outcomes.stream().filter(result -> !result).count());
        } finally {
            executor.shutdownNow();
            assertTrue(executor.awaitTermination(10, TimeUnit.SECONDS),
                    "upload workers did not terminate");
        }

        assertEquals((long) QUOTA, jdbc.queryForObject(
                "select count(*) from medical_documents where appointment_id = ?",
                Long.class, fixture.appointmentId()));
        List<String> keys = jdbc.queryForList(
                "select storage_key from medical_documents where appointment_id = ? order by id",
                String.class, fixture.appointmentId());
        assertEquals(QUOTA, keys.size());
        assertEquals(QUOTA, keys.stream().distinct().count());
        for (String key : keys) {
            assertTrue(Files.isRegularFile(STORAGE_DIR.resolve(key)),
                    "metadata row must have its stored file: " + key);
        }
        assertEquals((long) QUOTA, storedFileCount(fixture.appointmentId()),
                "quota-rejected uploads must not leave files behind");
    }

    @Test
    @DisplayName("patient list, explicit view and doctor download work on PostgreSQL with one access log per explicit read")
    void authorizedAccessWorksOnPostgres() {
        Fixture fixture = fixture();
        String storedKey = storage.store(fixture.appointmentId(), PDF);
        Long documentId = jdbc.queryForObject("""
                insert into medical_documents(appointment_id, uploaded_by_user_id, file_name, storage_key,
                                              mime_type, file_size)
                values (?, ?, 'scan.pdf', ?, 'application/pdf', ?) returning id
                """, Long.class, fixture.appointmentId(), fixture.patientId(), storedKey, PDF.length);

        assertEquals(1, documentService.listForAppointment(fixture.patientId(), fixture.appointmentId()).size());
        assertEquals(1, documentService.listForAppointment(fixture.doctorUserId(), fixture.appointmentId()).size());
        assertEquals(0L, jdbc.queryForObject(
                "select count(*) from document_access_logs where document_id = ?",
                Long.class, documentId), "listing must not write an access log");

        assertEquals(documentId, documentService.view(fixture.patientId(), documentId).id());
        DownloadedFile download = documentService.download(fixture.doctorUserId(), documentId);
        assertEquals("scan.pdf", download.fileName());
        assertEquals(PDF.length, download.content().length);

        assertEquals(1L, jdbc.queryForObject(
                "select count(*) from document_access_logs where document_id = ? and action = 'VIEW'",
                Long.class, documentId));
        assertEquals(1L, jdbc.queryForObject(
                "select count(*) from document_access_logs where document_id = ? and action = 'DOWNLOAD'",
                Long.class, documentId));
    }

    private void awaitBlockedOnAppointmentLock(Set<Integer> pids, int expected) throws Exception {
        long deadline = System.currentTimeMillis() + 20_000;
        while (System.currentTimeMillis() < deadline) {
            if (pids.size() == expected) {
                String in = pids.stream().map(String::valueOf).collect(Collectors.joining(","));
                Integer blocked = jdbc.queryForObject(
                        "select count(*) from pg_stat_activity where pid in (" + in
                                + ") and wait_event_type = 'Lock'", Integer.class);
                if (blocked != null && blocked == expected) {
                    return;
                }
            }
            Thread.sleep(50);
        }
        fail("expected " + expected + " upload transactions to wait on the appointment row lock; pids=" + pids);
    }

    private long storedFileCount(long appointmentId) throws IOException {
        Path directory = STORAGE_DIR.resolve("appointments").resolve(Long.toString(appointmentId));
        if (!Files.exists(directory)) {
            return 0;
        }
        try (var paths = Files.walk(directory)) {
            return paths.filter(Files::isRegularFile).count();
        }
    }

    private Fixture fixture() {
        String suffix = UUID.randomUUID().toString().replace("-", "");
        long patientId = createUser("PATIENT", "PG Patient", suffix);
        long doctorUserId = createUser("DOCTOR", "PG Doctor", suffix);
        long specialtyId = jdbc.queryForObject(
                "insert into specialties(name) values (?) returning id",
                Long.class, "PG Specialty " + suffix);
        long doctorId = jdbc.queryForObject(
                "insert into doctors(user_id, specialty_id, license_number) values (?, ?, ?) returning id",
                Long.class, doctorUserId, specialtyId, "PG-LIC-" + suffix);
        jdbc.update("update doctors set verification_status = 'VERIFIED', verified_at = now(), "
                        + "fee_in_person = 400000.00, fee_virtual = 400000.00, is_accepting_bookings = true "
                        + "where id = ?", doctorId);
        Instant start = NOW.plusSeconds(2 * 86_400L);
        long slotId = jdbc.queryForObject(
                "insert into availability_slots(doctor_id, start_at, end_at, session_type_code, "
                        + "meeting_url, is_open) values (?, ?, ?, 'VIRTUAL', ?, true) returning id",
                Long.class, doctorId, Timestamp.from(start), Timestamp.from(start.plusSeconds(1800)),
                "https://example.test/pg/" + UUID.randomUUID());
        long appointmentId = jdbc.queryForObject(
                "insert into appointments(patient_id, doctor_id, slot_id, start_at, end_at, status, "
                        + "session_type_code) values (?, ?, ?, ?, ?, 'CONFIRMED', 'VIRTUAL') returning id",
                Long.class, patientId, doctorId, slotId, Timestamp.from(start),
                Timestamp.from(start.plusSeconds(1800)));
        return new Fixture(patientId, doctorUserId, doctorId, appointmentId);
    }

    private long createUser(String role, String fullName, String suffix) {
        return jdbc.queryForObject(
                "insert into users(email, password_hash, full_name, national_id, role_id) "
                        + "values (?, 'test-hash', ?, ?, (select id from roles where name = ?)) returning id",
                Long.class, "meddocs-" + role.toLowerCase() + "-" + suffix + "@example.test",
                fullName, nationalId(suffix, role), role);
    }

    private static String nationalId(String suffix, String role) {
        long value = Math.floorMod(
                Long.parseUnsignedLong(suffix.substring(0, 15), 16) + role.hashCode(),
                9_000_000_000L) + 1_000_000_000L;
        return String.format("%010d", value);
    }

    private static Path createStorageDir() {
        try {
            return Files.createTempDirectory("hamyar-pg-medical-documents-");
        } catch (IOException exception) {
            throw new UncheckedIOException(exception);
        }
    }

    private static String env(String name, String fallback) {
        String value = System.getenv(name);
        return value == null || value.isBlank() ? fallback : value;
    }

    private record Fixture(long patientId, long doctorUserId, long doctorId, long appointmentId) {
    }
}
