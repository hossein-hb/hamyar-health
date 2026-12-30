package ir.ArkByte.hamyar.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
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

import ir.ArkByte.hamyar.appointment.api.dto.AppointmentResponse;
import ir.ArkByte.hamyar.appointment.api.dto.BookAppointmentRequest;
import ir.ArkByte.hamyar.appointment.api.dto.BookAppointmentResponse;
import ir.ArkByte.hamyar.appointment.domain.ConsultationType;
import ir.ArkByte.hamyar.appointment.service.AppointmentService;
import ir.ArkByte.hamyar.auth.otp.OtpService;
import ir.ArkByte.hamyar.auth.service.AccessTokenStore;
import ir.ArkByte.hamyar.common.exception.ResourceNotFoundException;
import ir.ArkByte.hamyar.payment.domain.PaymentStatus;
import ir.ArkByte.hamyar.payment.gateway.PaymentGateway;

/** Real PostgreSQL coverage for appointment detail privacy, reason storage and payment summary rules. */
@SpringBootTest(webEnvironment = WebEnvironment.MOCK, properties = {
        "spring.flyway.enabled=true",
        "spring.jpa.hibernate.ddl-auto=validate",
        "spring.task.scheduling.enabled=false",
        "hamyar.payment.refund.scheduling-enabled=false"
})
@EnabledIfEnvironmentVariable(named = "HAMYAR_PG_TEST_URL", matches = "jdbc:postgresql:.*")
@Import(AppointmentDetailPostgresIntegrationTest.FixedClockConfig.class)
class AppointmentDetailPostgresIntegrationTest {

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
    @DisplayName("detail trims the stored reason and is visible only to its patient and assigned doctor")
    void detailAuthorizesOnlyPartiesAndReturnsSafePatientData() {
        long patient = createUser("PATIENT", "Detail Patient");
        long otherPatient = createUser("PATIENT", "Other Patient");
        long admin = createUser("ADMIN", "Detail Admin");
        DoctorFixture doctor = createDoctor("Detail Doctor");
        DoctorFixture otherDoctor = createDoctor("Other Doctor");
        long slot = createSlot(doctor.doctorId(), NOW.plusSeconds(2 * 86_400L));
        jdbc.update("update commission_policies set active = false where active = true");
        jdbc.queryForObject(
                "insert into commission_policies(version, rate, active, created_by) "
                        + "values ((select coalesce(max(version), 0) + 1 from commission_policies), "
                        + "0.00, true, ?) returning id",
                Long.class, admin);

        BookAppointmentResponse booked = appointmentService.book(patient,
                new BookAppointmentRequest(doctor.doctorId(), slot, ConsultationType.VIRTUAL,
                        null, null, "  درد زانو  "));

        AppointmentResponse patientView = appointmentService.get(patient, booked.id());
        assertEquals("درد زانو", patientView.reason());
        assertNotNull(patientView.updatedAt());
        assertNull(patientView.patient());
        assertNull(patientView.payment());

        AppointmentResponse doctorView = appointmentService.get(doctor.userId(), booked.id());
        assertNotNull(doctorView.patient());
        assertEquals(patient, doctorView.patient().id().longValue());
        assertEquals("Detail Patient", doctorView.patient().name());
        assertEquals("درد زانو", doctorView.reason());
        assertNull(doctorView.payment());
        assertEquals(2, doctorView.patient().getClass().getRecordComponents().length);

        assertThrows(ResourceNotFoundException.class,
                () -> appointmentService.get(otherPatient, booked.id()));
        assertThrows(ResourceNotFoundException.class,
                () -> appointmentService.get(otherDoctor.userId(), booked.id()));
        assertThrows(ResourceNotFoundException.class,
                () -> appointmentService.get(admin, booked.id()));
    }

    @Test
    @Transactional
    @DisplayName("detail shows the linked appointment payment and ignores wallet top-ups")
    void detailShowsOnlyLinkedAppointmentPayment() {
        long patient = createUser("PATIENT", "Paying Patient");
        DoctorFixture doctor = createDoctor("Paying Doctor");
        long slot = createSlot(doctor.doctorId(), NOW.plusSeconds(3 * 86_400L));
        jdbc.update("update commission_policies set active = false where active = true");
        long policyId = jdbc.queryForObject(
                "insert into commission_policies(version, rate, active, created_by) "
                        + "values ((select coalesce(max(version), 0) + 1 from commission_policies), "
                        + "0.00, true, ?) returning id",
                Long.class, patient);

        BookAppointmentResponse booked = appointmentService.book(patient,
                new BookAppointmentRequest(doctor.doctorId(), slot, ConsultationType.VIRTUAL,
                        null, null, null));
        jdbc.update("update appointments set status = 'CONFIRMED', payment_expires_at = null where id = ?",
                booked.id());
        Instant paidAt = NOW.plusSeconds(60);
        jdbc.update("insert into payments(user_id, amount, currency, status, gateway, gateway_reference, "
                        + "description, created_at, updated_at, paid_at, purpose, appointment_id, doctor_id, "
                        + "commission_policy_id, commission_rate, doctor_allocation_amount, "
                        + "hamyar_commission_amount, funding_source, captured_amount) "
                        + "values (?, ?, 'IRT', 'APPROVED', 'MOCK', ?, 'appointment payment', now(), now(), "
                        + "?,'APPOINTMENT', ?, ?, ?, 0.00, 400000.00, 0.00, 'GATEWAY', ?)",
                patient, VIRTUAL_FEE, "gateway-" + UUID.randomUUID(), Timestamp.from(paidAt),
                booked.id(), doctor.doctorId(), policyId, VIRTUAL_FEE);
        jdbc.update("insert into payments(user_id, amount, currency, status, gateway, description, "
                        + "created_at, updated_at, paid_at, captured_amount) values (?, 100000.00, 'IRT', "
                        + "'APPROVED', 'MOCK', 'wallet top-up', now() + interval '1 minute', "
                        + "now() + interval '1 minute', now() + interval '1 minute', 100000.00)",
                patient);

        AppointmentResponse patientView = appointmentService.get(patient, booked.id());
        assertNotNull(patientView.payment());
        assertEquals(PaymentStatus.APPROVED, patientView.payment().status());
        assertEquals(0, VIRTUAL_FEE.compareTo(patientView.payment().amount()));
        assertEquals("IRT", patientView.payment().currency());
        assertEquals(paidAt, patientView.payment().paidAt());
        BigDecimal doctorNet = patientView.payment().doctorAllocationAmount();
        BigDecimal commission = patientView.payment().hamyarCommissionAmount();
        BigDecimal commissionRate = patientView.payment().commissionRate();
        assertNotNull(doctorNet);
        assertNotNull(commission);
        assertNotNull(commissionRate);
        assertEquals(0, VIRTUAL_FEE.compareTo(doctorNet));
        assertEquals(0, BigDecimal.ZERO.compareTo(commission));
        assertEquals(0, BigDecimal.ZERO.compareTo(commissionRate));
        assertEquals(0, doctorNet.add(commission).compareTo(patientView.payment().amount()));

        AppointmentResponse doctorView = appointmentService.get(doctor.userId(), booked.id());
        assertNotNull(doctorView.payment());
        assertEquals(PaymentStatus.APPROVED, doctorView.payment().status());
    }

    private long createUser(String role, String fullName) {
        String suffix = suffix();
        return jdbc.queryForObject(
                "insert into users(email, password_hash, full_name, national_id, role_id) "
                        + "values (?, 'test-hash', ?, ?, (select id from roles where name = ?)) returning id",
                Long.class, "detail-" + role.toLowerCase() + "-" + suffix + "@example.test",
                fullName, nationalId(suffix), role);
    }

    private DoctorFixture createDoctor(String fullName) {
        String suffix = suffix();
        long userId = createUser("DOCTOR", fullName);
        long specialtyId = jdbc.queryForObject(
                "insert into specialties(name) values (?) returning id",
                Long.class, "Detail Specialty " + suffix);
        long doctorId = jdbc.queryForObject(
                "insert into doctors(user_id, specialty_id, license_number) values (?, ?, ?) returning id",
                Long.class, userId, specialtyId, "DETAIL-LIC-" + suffix);
        jdbc.update("update doctors set verification_status = 'VERIFIED', verified_at = now(), "
                        + "fee_in_person = ?, fee_virtual = ?, is_accepting_bookings = true where id = ?",
                VIRTUAL_FEE, VIRTUAL_FEE, doctorId);
        return new DoctorFixture(doctorId, userId);
    }

    private long createSlot(long doctorId, Instant start) {
        return jdbc.queryForObject(
                "insert into availability_slots(doctor_id, start_at, end_at, session_type_code, "
                        + "meeting_url, is_open) values (?, ?, ?, 'VIRTUAL', ?, true) returning id",
                Long.class, doctorId, Timestamp.from(start), Timestamp.from(start.plusSeconds(1800)),
                "https://example.test/detail/" + UUID.randomUUID());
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

    private record DoctorFixture(long doctorId, long userId) {
    }
}
