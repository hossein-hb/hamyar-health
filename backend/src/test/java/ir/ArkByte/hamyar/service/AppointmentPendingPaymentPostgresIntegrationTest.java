package ir.ArkByte.hamyar.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Map;
import java.util.UUID;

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
import ir.ArkByte.hamyar.appointment.api.dto.RescheduleAppointmentRequest;
import ir.ArkByte.hamyar.appointment.domain.AppointmentStatus;
import ir.ArkByte.hamyar.appointment.domain.ConsultationType;
import ir.ArkByte.hamyar.common.exception.ConflictException;
import ir.ArkByte.hamyar.appointment.service.AppointmentService;
import ir.ArkByte.hamyar.auth.otp.OtpService;
import ir.ArkByte.hamyar.auth.service.AccessTokenStore;
import ir.ArkByte.hamyar.payment.gateway.PaymentGateway;

/**
 * Real PostgreSQL booking test: {@link AppointmentService#book} must create a valid
 * {@code PENDING_PAYMENT} row that satisfies the V39 constraints (including
 * {@code ck_appointments_pending_payment_hold}), hold the slot against a second booking, and
 * create no session, reminder or notification.
 */
@SpringBootTest(webEnvironment = WebEnvironment.MOCK, properties = {
        "spring.flyway.enabled=true",
        "spring.jpa.hibernate.ddl-auto=validate",
        "spring.task.scheduling.enabled=false",
        "hamyar.payment.refund.scheduling-enabled=false"
})
@EnabledIfEnvironmentVariable(named = "HAMYAR_PG_TEST_URL", matches = "jdbc:postgresql:.*")
@Import(AppointmentPendingPaymentPostgresIntegrationTest.FixedClockConfig.class)
class AppointmentPendingPaymentPostgresIntegrationTest {

    private static final Instant NOW = Instant.parse("2035-06-01T10:00:00Z");
    private static final Instant EXPIRES_AT = NOW.plusSeconds(15 * 60);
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
    @DisplayName("book stores a pending payment hold that satisfies V39 and rejects a second booking")
    void bookCreatesPendingPaymentHoldAndRejectsSecondBooking() {
        long patient = createPatient();
        long secondPatient = createPatient();
        long doctor = createDoctor();
        long slot = createSlot(doctor, NOW.plusSeconds(2 * 86_400L));
        ensureZeroCommissionPolicy();

        String holdConstraint = jdbc.queryForObject(
                "select pg_get_constraintdef(oid) from pg_constraint "
                        + "where conname = 'ck_appointments_pending_payment_hold'",
                String.class);
        assertNotNull(holdConstraint);
        assertTrue(holdConstraint.contains("PENDING_PAYMENT"));
        assertTrue(holdConstraint.contains("payment_expires_at"));
        assertTrue(holdConstraint.contains("price_amount"));

        BookAppointmentResponse response = appointmentService.book(patient,
                new BookAppointmentRequest(doctor, slot, ConsultationType.VIRTUAL, null, null));

        assertEquals(AppointmentStatus.PENDING_PAYMENT, response.status());
        assertEquals(EXPIRES_AT, response.paymentExpiresAt());
        assertEquals(java.util.List.of(), response.reminderIds());
        assertEquals(0, VIRTUAL_FEE.compareTo(response.priceAmount()));
        assertEquals("IRT", response.priceCurrency());

        Map<String, Object> row = jdbc.queryForMap(
                "select status, payment_expires_at, price_amount, price_currency "
                        + "from appointments where id = ?",
                response.id());
        assertEquals("PENDING_PAYMENT", row.get("status"));
        assertEquals(EXPIRES_AT,
                jdbc.queryForObject("select payment_expires_at from appointments where id = ?",
                        Timestamp.class, response.id()).toInstant());
        assertEquals(0, VIRTUAL_FEE.compareTo((BigDecimal) row.get("price_amount")));
        assertEquals("IRT", row.get("price_currency"));
        assertEquals(0, VIRTUAL_FEE.compareTo(jdbc.queryForObject(
                "select doctor_net_amount from appointments where id = ?", BigDecimal.class, response.id())));
        assertEquals(0, BigDecimal.ZERO.compareTo(jdbc.queryForObject(
                "select commission_amount from appointments where id = ?", BigDecimal.class, response.id())));
        assertEquals(0, BigDecimal.ZERO.compareTo(jdbc.queryForObject(
                "select commission_rate from appointments where id = ?", BigDecimal.class, response.id())));
        assertNotNull(jdbc.queryForObject(
                "select commission_policy_id from appointments where id = ?", Long.class, response.id()));

        assertEquals(0L, count("select count(*) from virtual_sessions where appointment_id = ?",
                response.id()));
        assertEquals(0L, count("select count(*) from reminders where appointment_id = ?",
                response.id()));
        assertEquals(0L, count("select count(*) from notifications where entity_id = ? "
                + "and entity_type = 'APPOINTMENT'", response.id()));

        ConflictException secondBooking = assertThrows(ConflictException.class,
                () -> appointmentService.book(secondPatient,
                        new BookAppointmentRequest(doctor, slot, ConsultationType.VIRTUAL, null, null)));
        assertEquals("BIZ-002", secondBooking.getCode());
        assertEquals(409, secondBooking.getStatus().value());
        assertEquals(1L, count("select count(*) from appointments where slot_id = ?", slot));

        ConflictException reschedule = assertThrows(ConflictException.class,
                () -> appointmentService.reschedule(patient, response.id(),
                        new RescheduleAppointmentRequest(slot, ConsultationType.VIRTUAL)));
        assertEquals("BIZ-004", reschedule.getCode());
    }

    private long count(String sql, Object... args) {
        return jdbc.queryForObject(sql, Long.class, args);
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
        long version = count("select coalesce(max(version), 0) + 1 from commission_policies");
        jdbc.update("insert into commission_policies(version, rate, active, created_by) "
                + "values (?, 0.00, true, ?)", version, adminId);
    }

    private long createAdmin() {
        String suffix = suffix();
        return jdbc.queryForObject(
                "insert into users(email, password_hash, full_name, national_id, role_id) "
                        + "values (?, 'test-hash', 'Pending Admin', ?, "
                        + "(select id from roles where name='ADMIN')) returning id",
                Long.class, "pending-admin-" + suffix + "@example.test", nationalId(suffix));
    }

    private long createPatient() {
        String suffix = suffix();
        return jdbc.queryForObject(
                "insert into users(email, password_hash, full_name, national_id, role_id) "
                        + "values (?, 'test-hash', ?, ?, (select id from roles where name='PATIENT')) returning id",
                Long.class, "pending-patient-" + suffix + "@example.test", "Pending Patient",
                nationalId(suffix));
    }

    private long createDoctor() {
        String suffix = suffix();
        long userId = jdbc.queryForObject(
                "insert into users(email, password_hash, full_name, national_id, role_id) "
                        + "values (?, 'test-hash', ?, ?, (select id from roles where name='DOCTOR')) returning id",
                Long.class, "pending-doctor-" + suffix + "@example.test", "Pending Doctor",
                nationalId(suffix));
        long specialtyId = jdbc.queryForObject(
                "insert into specialties(name) values (?) returning id",
                Long.class, "Pending Specialty " + suffix);
        long doctorId = jdbc.queryForObject(
                "insert into doctors(user_id, specialty_id, license_number) values (?, ?, ?) returning id",
                Long.class, userId, specialtyId, "PENDING-LIC-" + suffix);
        jdbc.update("update doctors set verification_status = 'VERIFIED', verified_at = now(), "
                        + "fee_in_person = ?, fee_virtual = ?, is_accepting_bookings = true where id = ?",
                VIRTUAL_FEE, VIRTUAL_FEE, doctorId);
        return doctorId;
    }

    private long createSlot(long doctorId, Instant start) {
        return jdbc.queryForObject(
                "insert into availability_slots(doctor_id, start_at, end_at, session_type_code, "
                        + "meeting_url, is_open) values (?, ?, ?, 'VIRTUAL', ?, true) returning id",
                Long.class, doctorId, Timestamp.from(start), Timestamp.from(start.plusSeconds(1800)),
                "https://example.test/pending/" + UUID.randomUUID());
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
