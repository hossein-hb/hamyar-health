package ir.ArkByte.hamyar.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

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
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.annotation.Transactional;

import ir.ArkByte.hamyar.appointment.api.dto.BookAppointmentRequest;
import ir.ArkByte.hamyar.appointment.api.dto.BookAppointmentResponse;
import ir.ArkByte.hamyar.appointment.api.dto.CancelAppointmentRequest;
import ir.ArkByte.hamyar.appointment.domain.AppointmentStatus;
import ir.ArkByte.hamyar.appointment.domain.ConsultationType;
import ir.ArkByte.hamyar.appointment.service.AppointmentService;
import ir.ArkByte.hamyar.auth.otp.OtpService;
import ir.ArkByte.hamyar.auth.service.AccessTokenStore;
import ir.ArkByte.hamyar.common.exception.ConflictException;
import ir.ArkByte.hamyar.payment.gateway.PaymentGateway;

/**
 * Real PostgreSQL checks of lazy payment-hold expiry: a due {@code PENDING_PAYMENT} row is expired
 * before a second booking, the same slot can then be booked again without violating V39, two
 * concurrent bookings of the expired hold leave one winner without a deadlock, and cancelling an
 * unpaid hold leaves no financial or notification row behind.
 */
@SpringBootTest(webEnvironment = WebEnvironment.MOCK, properties = {
        "spring.flyway.enabled=true",
        "spring.jpa.hibernate.ddl-auto=validate",
        "spring.task.scheduling.enabled=false",
        "hamyar.payment.refund.scheduling-enabled=false"
})
@EnabledIfEnvironmentVariable(named = "HAMYAR_PG_TEST_URL", matches = "jdbc:postgresql:.*")
@Import(AppointmentExpiryPostgresIntegrationTest.FixedClockConfig.class)
class AppointmentExpiryPostgresIntegrationTest {

    private static final Instant NOW = Instant.parse("2035-06-01T10:00:00Z");
    private static final BigDecimal VIRTUAL_FEE = new BigDecimal("400000.00");

    @DynamicPropertySource
    static void postgresProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", () -> System.getenv("HAMYAR_PG_TEST_URL"));
        registry.add("spring.datasource.username", () -> env("HAMYAR_PG_TEST_USERNAME", "postgres"));
        registry.add("spring.datasource.password", () -> env("HAMYAR_PG_TEST_PASSWORD", ""));
        registry.add("spring.datasource.driver-class-name", () -> "org.postgresql.Driver");
    }

    @Autowired private AppointmentService appointmentService;
    @Autowired private JdbcTemplate jdbc;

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

    @Test
    @Transactional
    @DisplayName("expired hold is released and the same slot can be booked again with V39 constraints")
    void expiredHoldReleasesSlotForAnotherPatient() {
        long patient = createPatient();
        long otherPatient = createPatient();
        long doctor = createDoctor();
        long slot = createSlot(doctor, NOW.plusSeconds(2 * 86_400L));

        BookAppointmentResponse first = appointmentService.book(patient,
                new BookAppointmentRequest(doctor, slot, ConsultationType.VIRTUAL, null, null));
        jdbc.update("update appointments set payment_expires_at = ? where id = ?",
                Timestamp.from(NOW.minusSeconds(1)), first.id());

        BookAppointmentResponse second = appointmentService.book(otherPatient,
                new BookAppointmentRequest(doctor, slot, ConsultationType.VIRTUAL, null, null));

        assertNotEquals(first.id(), second.id());
        assertEquals(AppointmentStatus.PENDING_PAYMENT, second.status());
        assertEquals("EXPIRED", jdbc.queryForObject(
                "select status from appointments where id = ?", String.class, first.id()));
        assertEquals(1L, count("select count(*) from appointments where slot_id = ? "
                + "and status = 'PENDING_PAYMENT'", slot));
        assertEquals(2L, count("select count(*) from appointments where slot_id = ?", slot));
    }

    @Test
    @Transactional
    @DisplayName("cancelling an unpaid hold records no cancellation, refund or notification row")
    void cancellingUnpaidHoldHasNoFinancialOrNotificationRows() {
        long patient = createPatient();
        long doctor = createDoctor();
        long slot = createSlot(doctor, NOW.plusSeconds(3 * 86_400L));

        BookAppointmentResponse booked = appointmentService.book(patient,
                new BookAppointmentRequest(doctor, slot, ConsultationType.VIRTUAL, null, null));
        appointmentService.cancel(patient, booked.id(), new CancelAppointmentRequest("انصراف"));

        assertEquals("CANCELLED", jdbc.queryForObject(
                "select status from appointments where id = ?", String.class, booked.id()));
        assertEquals(patient, jdbc.queryForObject(
                "select cancelled_by_user_id from appointments where id = ?", Long.class, booked.id()));
        assertEquals("انصراف", jdbc.queryForObject(
                "select cancellation_reason from appointments where id = ?", String.class, booked.id()));
        assertEquals(0L, count("select count(*) from appointment_cancellations where appointment_id = ?",
                booked.id()));
        assertEquals(0L, count("select count(*) from payments where appointment_id = ?", booked.id()));
        assertEquals(0L, count("select count(*) from notifications where entity_id = ? "
                + "and entity_type = 'APPOINTMENT'", booked.id()));
    }

    @Test
    @DisplayName("two concurrent bookings of an expired hold produce one winner without deadlock")
    void concurrentBookingsOfExpiredHoldHaveSingleWinner() throws Exception {
        long patientOne = createPatient();
        long patientTwo = createPatient();
        long doctor = createDoctor();
        Instant start = NOW.plusSeconds(4 * 86_400L);
        long slot = createSlot(doctor, start);
        long expiredId = jdbc.queryForObject(
                "insert into appointments(patient_id, doctor_id, slot_id, start_at, end_at, status, "
                        + "session_type_code, price_amount, price_currency, payment_expires_at) "
                        + "values (?, ?, ?, ?, ?, 'PENDING_PAYMENT', 'VIRTUAL', ?, 'IRT', ?) returning id",
                Long.class, patientOne, doctor, slot, Timestamp.from(start),
                Timestamp.from(start.plusSeconds(1800)), VIRTUAL_FEE,
                Timestamp.from(NOW.minusSeconds(60)));

        ExecutorService pool = Executors.newFixedThreadPool(2);
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch go = new CountDownLatch(1);
        try {
            Future<Object> first = pool.submit(() -> raceBooking(ready, go, patientOne, doctor, slot));
            Future<Object> second = pool.submit(() -> raceBooking(ready, go, patientTwo, doctor, slot));
            assertTrue(ready.await(10, TimeUnit.SECONDS));
            go.countDown();

            Object firstResult = first.get(30, TimeUnit.SECONDS);
            Object secondResult = second.get(30, TimeUnit.SECONDS);
            long winners = List.of(firstResult, secondResult).stream()
                    .filter(result -> result instanceof BookAppointmentResponse).count();
            long conflicts = List.of(firstResult, secondResult).stream()
                    .filter(result -> result instanceof ConflictException conflict
                            && "BIZ-002".equals(conflict.getCode())).count();
            assertEquals(1L, winners);
            assertEquals(1L, conflicts);
        } finally {
            pool.shutdownNow();
        }

        assertEquals("EXPIRED", jdbc.queryForObject(
                "select status from appointments where id = ?", String.class, expiredId));
        assertEquals(1L, count("select count(*) from appointments where slot_id = ? "
                + "and status = 'PENDING_PAYMENT'", slot));
    }

    private Object raceBooking(CountDownLatch ready, CountDownLatch go, long patient, long doctor,
                               long slot) throws InterruptedException {
        ready.countDown();
        go.await(10, TimeUnit.SECONDS);
        try {
            return appointmentService.book(patient,
                    new BookAppointmentRequest(doctor, slot, ConsultationType.VIRTUAL, null, null));
        } catch (ConflictException conflict) {
            return conflict;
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
                Long.class, "expiry-patient-" + suffix + "@example.test", "Expiry Patient",
                nationalId(suffix));
    }

    private long createDoctor() {
        String suffix = suffix();
        long userId = jdbc.queryForObject(
                "insert into users(email, password_hash, full_name, national_id, role_id) "
                        + "values (?, 'test-hash', ?, ?, (select id from roles where name='DOCTOR')) returning id",
                Long.class, "expiry-doctor-" + suffix + "@example.test", "Expiry Doctor",
                nationalId(suffix));
        long specialtyId = jdbc.queryForObject(
                "insert into specialties(name) values (?) returning id",
                Long.class, "Expiry Specialty " + suffix);
        long doctorId = jdbc.queryForObject(
                "insert into doctors(user_id, specialty_id, license_number) values (?, ?, ?) returning id",
                Long.class, userId, specialtyId, "EXPIRY-LIC-" + suffix);
        jdbc.update("update doctors set verification_status = 'VERIFIED', verified_at = now(), "
                        + "fee_in_person = ?, fee_virtual = ?, is_accepting_bookings = true where id = ?",
                VIRTUAL_FEE, VIRTUAL_FEE, doctorId);
        ensureZeroCommissionPolicy();
        return doctorId;
    }

    private void ensureZeroCommissionPolicy() {
        var admins = jdbc.queryForList(
                "select id from users where role_id = (select id from roles where name='ADMIN') limit 1",
                Long.class);
        long adminId = admins.isEmpty() ? createAdmin() : admins.get(0);
        if (count("select count(*) from commission_policies where active = true and rate = 0.00") > 0L) {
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
                        + "values (?, 'test-hash', 'Expiry Admin', ?, "
                        + "(select id from roles where name='ADMIN')) returning id",
                Long.class, "expiry-admin-" + suffix + "@example.test", nationalId(suffix));
    }

    private long createSlot(long doctorId, Instant start) {
        return jdbc.queryForObject(
                "insert into availability_slots(doctor_id, start_at, end_at, session_type_code, "
                        + "meeting_url, is_open) values (?, ?, ?, 'VIRTUAL', ?, true) returning id",
                Long.class, doctorId, Timestamp.from(start), Timestamp.from(start.plusSeconds(1800)),
                "https://example.test/expiry/" + UUID.randomUUID());
    }

    private static String suffix() {
        return UUID.randomUUID().toString().replace("-", "");
    }

    private static String nationalId(String suffix) {
        long value = Math.floorMod(Long.parseUnsignedLong(suffix.substring(0, 15), 16), 9_000_000_000L)
                + 1_000_000_000L;
        return String.format("%010d", value);
    }

    private static String env(String name, String fallback) {
        String value = System.getenv(name);
        return value == null || value.isBlank() ? fallback : value;
    }
}
