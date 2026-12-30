package ir.ArkByte.hamyar.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import ir.ArkByte.hamyar.appointment.api.dto.BookAppointmentRequest;
import ir.ArkByte.hamyar.appointment.api.dto.BookAppointmentResponse;
import ir.ArkByte.hamyar.appointment.domain.AppointmentStatus;
import ir.ArkByte.hamyar.appointment.domain.ConsultationType;
import ir.ArkByte.hamyar.appointment.service.AppointmentPaymentExpiryProcessor;
import ir.ArkByte.hamyar.appointment.service.AppointmentPaymentExpiryService;
import ir.ArkByte.hamyar.appointment.service.AppointmentService;
import ir.ArkByte.hamyar.auth.otp.OtpService;
import ir.ArkByte.hamyar.auth.service.AccessTokenStore;
import ir.ArkByte.hamyar.common.exception.ConflictException;
import ir.ArkByte.hamyar.payment.domain.Payment;
import ir.ArkByte.hamyar.payment.gateway.PaymentGateway;
import ir.ArkByte.hamyar.payment.gateway.PaymentInitResult;
import ir.ArkByte.hamyar.payment.gateway.PaymentVerifyResult;
import ir.ArkByte.hamyar.payment.service.PaymentService;
import ir.ArkByte.hamyar.wallet.service.WalletService;

@SpringBootTest(webEnvironment = WebEnvironment.MOCK, properties = {
        "spring.flyway.enabled=true",
        "spring.jpa.hibernate.ddl-auto=validate",
        "spring.task.scheduling.enabled=false",
        "hamyar.payment.refund.scheduling-enabled=false",
        "hamyar.appointment.payment-expiry.enabled=false"
})
@EnabledIfEnvironmentVariable(named = "HAMYAR_PG_TEST_URL", matches = "jdbc:postgresql:.*")
class AppointmentPaymentExpirySchedulerPostgresIntegrationTest {

    private static final BigDecimal FEE = new BigDecimal("400000.00");
    private static final BigDecimal WALLET_SEED = new BigDecimal("1000000.00");
    private static final String DOCTOR_NAME = "دکتر سارا همیار";

    @DynamicPropertySource
    static void postgresProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", () -> System.getenv("HAMYAR_PG_TEST_URL"));
        registry.add("spring.datasource.username", () -> env("HAMYAR_PG_TEST_USERNAME", "postgres"));
        registry.add("spring.datasource.password", () -> env("HAMYAR_PG_TEST_PASSWORD", ""));
        registry.add("spring.datasource.driver-class-name", () -> "org.postgresql.Driver");
    }

    @Autowired private AppointmentService appointmentService;
    @Autowired private AppointmentPaymentExpiryService expiryService;
    @Autowired private PaymentService paymentService;
    @Autowired private WalletService walletService;
    @Autowired private JdbcTemplate jdbc;
    @Autowired private Flyway flyway;

    @MockitoBean private PaymentGateway paymentGateway;
    @MockitoBean private OtpService otpService;
    @MockitoBean private AccessTokenStore accessTokenStore;

    @Test
    @DisplayName("V41 adds the column, partial index and notification type CHECK")
    void migrationAddsColumnIndexAndCheck() {
        assertEquals(0, flyway.info().pending().length,
                "all PostgreSQL migrations must be applied before checking the V41 schema objects");
        assertNotNull(flyway.info().current(), "Flyway must report an applied schema version");
        flyway.validate();

        assertEquals("timestamp with time zone", jdbc.queryForObject(
                "select data_type from information_schema.columns where table_name='appointments' "
                        + "and column_name='payment_expiry_notified_at'", String.class));
        assertEquals("YES", jdbc.queryForObject(
                "select is_nullable from information_schema.columns where table_name='appointments' "
                        + "and column_name='payment_expiry_notified_at'", String.class));

        String indexDef = jdbc.queryForObject(
                "select indexdef from pg_indexes where schemaname=current_schema() "
                        + "and indexname='ix_appt_payment_expiry_notify'", String.class);
        assertNotNull(indexDef);
        assertTrue(indexDef.contains("EXPIRED"), indexDef);
        assertTrue(indexDef.contains("payment_expires_at IS NOT NULL"), indexDef);
        assertTrue(indexDef.contains("payment_expiry_notified_at IS NULL"), indexDef);

        String typeConstraint = jdbc.queryForObject(
                "select pg_get_constraintdef(oid) from pg_constraint where conname='ck_notifications_type'",
                String.class);
        assertTrue(typeConstraint.contains("APPOINTMENT_PAYMENT_EXPIRED"), typeConstraint);
    }

    @Test
    @DisplayName("two concurrent scheduler runs expire and notify each appointment exactly once")
    void concurrentSchedulerRunsExpireAndNotifyOnce() throws Exception {
        ensureCommissionPolicy();
        long doctor = createDoctor();
        long doctorUserId = doctorUserId(doctor);
        long firstPatient = createPatient();
        long secondPatient = createPatient();
        long firstAppointment = book(firstPatient, doctor, createSlot(doctor, Instant.now().plusSeconds(3L * 86_400)));
        long secondAppointment = book(secondPatient, doctor, createSlot(doctor, Instant.now().plusSeconds(4L * 86_400)));
        makeDeadlinePast(firstAppointment);
        makeDeadlinePast(secondAppointment);

        List<Outcome> outcomes = racePair(expiryService::runOnce, expiryService::runOnce);

        assertTrue(outcomes.stream().allMatch(Outcome::succeeded), outcomes.toString());
        for (long appointmentId : List.of(firstAppointment, secondAppointment)) {
            assertEquals("EXPIRED", scalarString(
                    "select status from appointments where id=?", appointmentId));
            assertNotNull(jdbc.queryForObject(
                    "select payment_expiry_notified_at from appointments where id=?",
                    Timestamp.class, appointmentId));
            assertEquals(1L, expiryNotificationCount(appointmentId));
        }
        assertEquals(1L, scalar("select count(*) from notifications where entity_id=? "
                + "and type='APPOINTMENT_PAYMENT_EXPIRED' and user_id=?", firstAppointment, firstPatient));
        assertEquals(1L, scalar("select count(*) from notifications where entity_id=? "
                + "and type='APPOINTMENT_PAYMENT_EXPIRED' and user_id=?", secondAppointment, secondPatient));
        assertEquals(0L, scalar("select count(*) from notifications where entity_id in (?, ?) "
                + "and type='APPOINTMENT_PAYMENT_EXPIRED' and user_id=?",
                firstAppointment, secondAppointment, doctorUserId));

        Map<String, Object> notification = jdbc.queryForMap(
                "select user_id, type, entity_type, entity_id, title, body from notifications "
                        + "where entity_type='APPOINTMENT' and entity_id=? "
                        + "and type='APPOINTMENT_PAYMENT_EXPIRED'", firstAppointment);
        assertEquals(firstPatient, ((Number) notification.get("user_id")).longValue());
        assertEquals("APPOINTMENT_PAYMENT_EXPIRED", notification.get("type"));
        assertEquals("APPOINTMENT", notification.get("entity_type"));
        assertEquals(firstAppointment, ((Number) notification.get("entity_id")).longValue());
        assertEquals(AppointmentPaymentExpiryProcessor.EXPIRY_NOTIFICATION_TITLE, notification.get("title"));
        String body = notification.get("body").toString();
        assertTrue(body.contains(DOCTOR_NAME), body);
        assertFalse(body.contains("400000"), body);

        Instant firstNotifiedAt = jdbc.queryForObject(
                "select payment_expiry_notified_at from appointments where id=?",
                Timestamp.class, firstAppointment).toInstant();
        expiryService.runOnce();
        assertEquals(1L, expiryNotificationCount(firstAppointment));
        assertEquals(1L, expiryNotificationCount(secondAppointment));
        assertEquals(firstNotifiedAt, jdbc.queryForObject(
                "select payment_expiry_notified_at from appointments where id=?",
                Timestamp.class, firstAppointment).toInstant());
    }

    @Test
    @DisplayName("a lazily expired appointment is notified once by the scheduler and not the doctor")
    void lazyExpiredAppointmentGetsOnePatientNotification() {
        long doctor = createDoctor();
        long doctorUserId = doctorUserId(doctor);
        long patient = createPatient();
        long appointment = book(patient, doctor,
                createSlot(doctor, Instant.now().plusSeconds(5L * 86_400)));
        makeDeadlinePast(appointment);

        appointmentService.get(patient, appointment);
        assertEquals("EXPIRED", scalarString("select status from appointments where id=?", appointment));
        assertEquals(0L, expiryNotificationCount(appointment));

        expiryService.runOnce();
        assertEquals(1L, expiryNotificationCount(appointment));
        assertEquals(1L, scalar("select count(*) from notifications where entity_id=? "
                + "and type='APPOINTMENT_PAYMENT_EXPIRED' and user_id=?", appointment, patient));
        assertEquals(0L, scalar("select count(*) from notifications where entity_id=? "
                + "and type='APPOINTMENT_PAYMENT_EXPIRED' and user_id=?", appointment, doctorUserId));

        expiryService.runOnce();
        assertEquals(1L, expiryNotificationCount(appointment));
    }

    @Test
    @DisplayName("the slot can be booked again after the scheduler expires the hold")
    void slotIsRebookableAfterSchedulerExpiry() {
        long doctor = createDoctor();
        long patient = createPatient();
        long otherPatient = createPatient();
        long slot = createSlot(doctor, Instant.now().plusSeconds(6L * 86_400));
        long first = book(patient, doctor, slot);
        makeDeadlinePast(first);

        expiryService.runOnce();

        assertEquals("EXPIRED", scalarString("select status from appointments where id=?", first));
        long second = book(otherPatient, doctor, slot);
        assertTrue(second != first);
        assertEquals("PENDING_PAYMENT", scalarString("select status from appointments where id=?", second));
    }

    @Test
    @DisplayName("scheduler and wallet payment race at the deadline; only one outcome wins without a deadlock")
    void schedulerAndWalletPaymentRaceAtDeadline() throws Exception {
        ensureCommissionPolicy();
        long doctor = createDoctor();
        long patient = createPatient();
        long slot = createSlot(doctor, Instant.now().plusSeconds(7L * 86_400));
        long appointment = book(patient, doctor, slot);
        creditWallet(patient);
        jdbc.update("update appointments set payment_expires_at=? where id=?",
                Timestamp.from(Instant.now().plusMillis(150)), appointment);

        List<Outcome> outcomes = racePair(
                () -> paymentService.payAppointmentFromWallet(patient, appointment),
                expiryService::runOnce);

        assertTrue(outcomes.get(1).succeeded(), "scheduler failed: " + outcomes.get(1).failure());
        if (outcomes.get(0).succeeded()) {
            assertEquals("CONFIRMED", scalarString(
                    "select status from appointments where id=?", appointment));
            assertEquals(0L, expiryNotificationCount(appointment));
            assertEquals(0, money("select balance from wallets where user_id=?", patient)
                    .compareTo(WALLET_SEED.subtract(FEE)));
            expiryService.runOnce();
            assertEquals(0L, expiryNotificationCount(appointment));
            assertEquals("CONFIRMED", scalarString(
                    "select status from appointments where id=?", appointment));
        } else {
            assertTrue(outcomes.get(0).failure() instanceof ConflictException,
                    "unexpected wallet failure: " + outcomes.get(0).failure());
            assertEquals("EXPIRED", scalarString(
                    "select status from appointments where id=?", appointment));
            assertEquals(0, money("select balance from wallets where user_id=?", patient)
                    .compareTo(WALLET_SEED));
            assertEquals(0L, scalar("select count(*) from payments where appointment_id=?", appointment));
            assertEquals(0L, scalar("select count(*) from payment_allocations where appointment_id=?",
                    appointment));
            expiryService.runOnce();
            assertEquals(1L, expiryNotificationCount(appointment));
        }
    }

    @Test
    @DisplayName("a wallet payment before the deadline confirms and prevents an expiry notification")
    void walletPaymentBeforeDeadlinePreventsExpiryNotification() {
        ensureCommissionPolicy();
        long doctor = createDoctor();
        long patient = createPatient();
        long slot = createSlot(doctor, Instant.now().plusSeconds(8L * 86_400));
        long appointment = book(patient, doctor, slot);
        creditWallet(patient);

        expiryService.runOnce();
        assertEquals("PENDING_PAYMENT", scalarString(
                "select status from appointments where id=?", appointment));
        assertEquals(0L, expiryNotificationCount(appointment));

        paymentService.payAppointmentFromWallet(patient, appointment);
        expiryService.runOnce();

        assertEquals("CONFIRMED", scalarString(
                "select status from appointments where id=?", appointment));
        assertEquals(0L, expiryNotificationCount(appointment));
        assertEquals(0, money("select balance from wallets where user_id=?", patient)
                .compareTo(WALLET_SEED.subtract(FEE)));
    }

    @Test
    @DisplayName("scheduler expires a pending gateway payment and a late callback still queues a full refund")
    void pendingGatewayPaymentExpiresAndLateCallbackStillRefunds() {
        ensureCommissionPolicy();
        long doctor = createDoctor();
        long patient = createPatient();
        long slot = createSlot(doctor, Instant.now().plusSeconds(9L * 86_400));
        long appointment = book(patient, doctor, slot);

        String authority = "SCHED-AUTH-" + UUID.randomUUID();
        when(paymentGateway.gatewayName()).thenReturn("MOCK");
        when(paymentGateway.initiate(any(Payment.class)))
                .thenReturn(new PaymentInitResult(authority, null, "http://mock.invalid/pay"));
        Long paymentId = paymentService.initiateAppointment(patient, appointment).paymentId();

        makeDeadlinePast(appointment);
        expiryService.runOnce();

        assertEquals("EXPIRED", scalarString("select status from appointments where id=?", appointment));
        assertEquals("EXPIRED", scalarString("select status from payments where id=?", paymentId));
        assertEquals(1L, expiryNotificationCount(appointment));

        String gatewayReference = "SCHED-LATE-" + UUID.randomUUID();
        when(paymentGateway.verify(any(Payment.class), anyMap()))
                .thenReturn(new PaymentVerifyResult(true, true, gatewayReference, "verified"));
        var callback = paymentService.processCallback(paymentId,
                Map.of("authority", authority, "success", "true"));

        assertTrue(callback.accepted());
        assertEquals("APPROVED", scalarString("select status from payments where id=?", paymentId));
        assertMoney(FEE, money("select captured_amount from payments where id=?", paymentId));
        assertMoney(FEE, money("select refund_reserved_amount from payments where id=?", paymentId));
        assertMoney(BigDecimal.ZERO, money("select amount_refunded from payments where id=?", paymentId));
        assertEquals(1L, scalar("select count(*) from refund_transactions where payment_id=? "
                + "and amount=? and status='PENDING' and execution_mode='SIMULATED'", paymentId, FEE));
        assertEquals(0L, scalar("select count(*) from payment_allocations where appointment_id=?",
                appointment));
        assertEquals(0L, scalar("select count(*) from doctor_financial_transactions where appointment_id=?",
                appointment));
        assertEquals(0L, scalar("select count(*) from platform_financial_transactions where appointment_id=?",
                appointment));
        assertEquals("EXPIRED", scalarString("select status from appointments where id=?", appointment));
        assertEquals(1L, expiryNotificationCount(appointment));
        assertEquals(0L, scalar("select count(*) from notifications where entity_id=? "
                + "and type='APPOINTMENT_BOOKED'", appointment));

        // Keep the shared test database free of a leftover pending simulated refund.
        jdbc.update("update refund_transactions set status='SUCCEEDED', completed_at=now() "
                + "where payment_id=?", paymentId);
    }

    private List<Outcome> racePair(Runnable first, Runnable second) throws Exception {
        ExecutorService executor = Executors.newFixedThreadPool(2);
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        List<Future<Outcome>> futures = new ArrayList<>();
        try {
            for (Runnable work : List.of(first, second)) {
                futures.add(executor.submit(() -> {
                    ready.countDown();
                    await(start);
                    try {
                        work.run();
                        return new Outcome(true, null);
                    } catch (Throwable failure) {
                        return new Outcome(false, failure);
                    }
                }));
            }
            assertTrue(ready.await(20, TimeUnit.SECONDS), "race workers did not start");
            start.countDown();
            List<Outcome> outcomes = new ArrayList<>();
            for (Future<Outcome> future : futures) {
                outcomes.add(future.get(45, TimeUnit.SECONDS));
            }
            return outcomes;
        } finally {
            start.countDown();
            executor.shutdownNow();
            assertTrue(executor.awaitTermination(10, TimeUnit.SECONDS), "race workers did not terminate");
        }
    }

    private void makeDeadlinePast(long appointmentId) {
        jdbc.update("update appointments set payment_expires_at=? where id=?",
                Timestamp.from(Instant.now().minusSeconds(60)), appointmentId);
    }

    private long expiryNotificationCount(long appointmentId) {
        return scalar("select count(*) from notifications where entity_type='APPOINTMENT' "
                + "and entity_id=? and type='APPOINTMENT_PAYMENT_EXPIRED'", appointmentId);
    }

    private long book(long patientId, long doctorId, long slotId) {
        BookAppointmentResponse response = appointmentService.book(patientId,
                new BookAppointmentRequest(doctorId, slotId, ConsultationType.VIRTUAL, null, null));
        return response.id();
    }

    private long createPatient() {
        String suffix = suffix();
        return jdbc.queryForObject(
                "insert into users(email, password_hash, full_name, national_id, role_id) "
                        + "values (?, 'test-hash', ?, ?, (select id from roles where name='PATIENT')) returning id",
                Long.class, "sched-patient-" + suffix + "@example.test", "Scheduler Patient",
                nationalId(suffix));
    }

    private long createDoctor() {
        String suffix = suffix();
        long userId = jdbc.queryForObject(
                "insert into users(email, password_hash, full_name, national_id, role_id) "
                        + "values (?, 'test-hash', ?, ?, (select id from roles where name='DOCTOR')) returning id",
                Long.class, "sched-doctor-" + suffix + "@example.test", DOCTOR_NAME,
                nationalId(suffix));
        long specialtyId = jdbc.queryForObject(
                "insert into specialties(name) values (?) returning id",
                Long.class, "Scheduler Specialty " + suffix);
        long doctorId = jdbc.queryForObject(
                "insert into doctors(user_id, specialty_id, license_number) values (?, ?, ?) returning id",
                Long.class, userId, specialtyId, "SCHED-LIC-" + suffix);
        jdbc.update("update doctors set verification_status = 'VERIFIED', verified_at = now(), "
                        + "fee_in_person = ?, fee_virtual = ?, is_accepting_bookings = true where id = ?",
                FEE, FEE, doctorId);
        return doctorId;
    }

    private long doctorUserId(long doctorId) {
        return scalar("select user_id from doctors where id=?", doctorId);
    }

    private long createSlot(long doctorId, Instant start) {
        return jdbc.queryForObject(
                "insert into availability_slots(doctor_id, start_at, end_at, session_type_code, "
                        + "meeting_url, is_open) values (?, ?, ?, 'VIRTUAL', ?, true) returning id",
                Long.class, doctorId, Timestamp.from(start), Timestamp.from(start.plusSeconds(1800)),
                "https://example.test/scheduler/" + UUID.randomUUID());
    }

    private void ensureCommissionPolicy() {
        List<Long> admins = jdbc.queryForList(
                "select id from users where role_id=(select id from roles where name='ADMIN') limit 1",
                Long.class);
        long adminId = admins.isEmpty() ? createAdmin() : admins.get(0);
        if (scalar("select count(*) from commission_policies where active") == 0L) {
            long version = scalar("select coalesce(max(version), 0) + 1 from commission_policies");
            jdbc.update("insert into commission_policies(version, rate, active, created_by) "
                    + "values (?, 0.00, true, ?)", version, adminId);
        }
    }

    private long createAdmin() {
        String suffix = suffix();
        return jdbc.queryForObject(
                "insert into users(email, password_hash, full_name, national_id, role_id) "
                        + "values (?, 'test-hash', ?, ?, (select id from roles where name='ADMIN')) returning id",
                Long.class, "sched-admin-" + suffix + "@example.test", "Scheduler Admin",
                nationalId(suffix));
    }

    private void creditWallet(long patientId) {
        walletService.credit(patientId, WALLET_SEED, "PG_SCHED_TOP_UP",
                Math.abs(UUID.randomUUID().getMostSignificantBits()), "scheduler test seed");
    }

    private long scalar(String sql, Object... args) {
        return jdbc.queryForObject(sql, Long.class, args);
    }

    private String scalarString(String sql, Object... args) {
        return jdbc.queryForObject(sql, String.class, args);
    }

    private BigDecimal money(String sql, Object... args) {
        return jdbc.queryForObject(sql, BigDecimal.class, args);
    }

    private static void assertMoney(BigDecimal expected, BigDecimal actual) {
        assertNotNull(actual);
        assertEquals(0, expected.compareTo(actual), "expected " + expected + " but was " + actual);
    }

    private static void await(CountDownLatch latch) {
        try {
            if (!latch.await(20, TimeUnit.SECONDS)) {
                throw new IllegalStateException("race start barrier timed out");
            }
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(exception);
        }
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

    private record Outcome(boolean succeeded, Throwable failure) { }
}
