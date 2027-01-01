package ir.ArkByte.hamyar.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.math.BigDecimal;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.config.BeanPostProcessor;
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

import ir.ArkByte.hamyar.appointment.api.dto.BookAppointmentRequest;
import ir.ArkByte.hamyar.appointment.api.dto.BookAppointmentResponse;
import ir.ArkByte.hamyar.appointment.api.dto.ConfirmBookingProposalRequest;
import ir.ArkByte.hamyar.appointment.domain.ConsultationType;
import ir.ArkByte.hamyar.appointment.repository.AppointmentRepository;
import ir.ArkByte.hamyar.appointment.service.AppointmentService;
import ir.ArkByte.hamyar.appointment.service.BookingProposalService;
import ir.ArkByte.hamyar.auth.otp.OtpService;
import ir.ArkByte.hamyar.auth.service.AccessTokenStore;
import ir.ArkByte.hamyar.common.exception.ConflictException;
import ir.ArkByte.hamyar.common.exception.ResourceNotFoundException;
import ir.ArkByte.hamyar.doctor.api.dto.DoctorSlotResponse;
import ir.ArkByte.hamyar.doctor.api.dto.UpdateSlotRequest;
import ir.ArkByte.hamyar.doctor.repository.AvailabilitySlotRepository;
import ir.ArkByte.hamyar.doctor.service.AvailabilitySlotService;
import ir.ArkByte.hamyar.payment.gateway.PaymentGateway;

/**
 * Real PostgreSQL proofs for the M3-B3-A R1 correction. A due {@code PENDING_PAYMENT} hold is
 * placed on the target slot. Transaction T1 holds the slot lock and is paused at the shared
 * expiry protocol's candidate selection; T2 then runs proposal confirmation against the same slot. With the
 * correction T2 blocks on the slot row lock before running any expiry UPDATE, so the former
 * slot-then-appointment versus appointment-then-slot cycle cannot form.
 *
 * <p>A test-only delegating repository proxy synchronizes the two real transactions
 * deterministically, then forwards to the real Spring Data repositories. A short
 * {@code lock_timeout} bounds any unexpected wait. This class requires
 * {@code HAMYAR_PG_TEST_URL} to point at a disposable PostgreSQL database.</p>
 */
@SpringBootTest(webEnvironment = WebEnvironment.MOCK, properties = {
        "spring.flyway.enabled=true",
        "spring.jpa.hibernate.ddl-auto=validate",
        "spring.task.scheduling.enabled=false",
        "hamyar.payment.refund.scheduling-enabled=false",
        "hamyar.jaas.enabled=false",
        "hamyar.jitsi.enabled=false",
        "spring.datasource.hikari.connection-init-sql=SET lock_timeout = '5s'"
})
@EnabledIfEnvironmentVariable(named = "HAMYAR_PG_TEST_URL", matches = "jdbc:postgresql:.*")
@Import({BookingProposalConfirmPostgresIntegrationTest.FixedClockConfig.class,
        BookingProposalConfirmPostgresIntegrationTest.RaceHookConfig.class})
class BookingProposalConfirmPostgresIntegrationTest {

    private static final Instant NOW = Instant.parse("2035-06-01T10:00:00Z");
    private static final BigDecimal VIRTUAL_FEE = new BigDecimal("400000.00");
    private static final long RACE_TIMEOUT_SECONDS = 20;

    @DynamicPropertySource
    static void postgresProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", () -> System.getenv("HAMYAR_PG_TEST_URL"));
        registry.add("spring.datasource.username", () -> env("HAMYAR_PG_TEST_USERNAME", "postgres"));
        registry.add("spring.datasource.password", () -> env("HAMYAR_PG_TEST_PASSWORD", ""));
        registry.add("spring.datasource.driver-class-name", () -> "org.postgresql.Driver");
    }

    @Autowired private AppointmentService appointmentService;
    @Autowired private AvailabilitySlotService slotService;
    @Autowired private BookingProposalService proposalService;
    @Autowired private JdbcTemplate jdbc;

    private static final RaceCoordinator RACE = new RaceCoordinator();

    @MockitoBean private PaymentGateway paymentGateway;
    @MockitoBean private OtpService otpService;
    @MockitoBean private AccessTokenStore accessTokenStore;

    @BeforeEach
    void ensureZeroCommissionPolicy() {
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

    @Test
    @Timeout(60)
    @DisplayName("proposal confirmation waits for the slot lock before expiry when racing a booking")
    void confirmSerializesWithBookOnDueHold() throws Exception {
        DoctorIds doctor = createDoctor();
        long bookPatient = createPatient();
        long proposalPatient = createPatient();
        long slot = createSlot(doctor.doctorId());
        long dueAppointment = insertDueHold(bookPatient, doctor.doctorId(), slot);
        long proposal = insertProposal(proposalPatient, doctor, slot);
        RaceHooks hooks = RACE.begin();

        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            Future<Object> t1 = pool.submit(() -> capture(() -> appointmentService.book(bookPatient,
                    new BookAppointmentRequest(doctor.doctorId(), slot, ConsultationType.VIRTUAL,
                            null, null))));
            assertTrue(hooks.t1EnteredExpiry.await(10, TimeUnit.SECONDS),
                    "T1 must hold the slot lock and enter the shared expiry protocol");
            Future<Object> t2 = pool.submit(() -> capture(() -> proposalService.confirm(
                    proposalPatient, proposal, new ConfirmBookingProposalRequest(true))));
            assertTrue(hooks.t2AttemptedSlotLock.await(10, TimeUnit.SECONDS),
                    "T2 must reach the slot lock");
            assertEquals(1, hooks.expiryCalls.get(),
                    "T2 must not run the shared expiry protocol before it owns the slot lock");

            hooks.releaseT1.countDown();
            Object result1 = await("booking T1", t1);
            Object result2 = await("proposal confirmation T2", t2);
            assertNoDeadlock("booking T1", result1);
            assertNoDeadlock("proposal confirmation T2", result2);

            assertTrue(result1 instanceof BookAppointmentResponse, describe(result1));
            assertTrue(result2 instanceof ConflictException, describe(result2));
            assertEquals("BIZ-002", ((ConflictException) result2).getCode());
            long bookedId = ((BookAppointmentResponse) result1).id();

            assertEquals("EXPIRED", appointmentStatus(dueAppointment));
            assertEquals("PENDING_PAYMENT", appointmentStatus(bookedId));
            assertEquals(1L, count("select count(*) from appointments where slot_id = ? "
                    + "and status in ('PENDING', 'PENDING_PAYMENT', 'CONFIRMED')", slot));
            assertEquals("DRAFT", proposalStatus(proposal));
            assertNull(proposalAppointmentId(proposal));
            assertEquals(2L, count("select count(*) from appointments where slot_id = ?", slot));
        } finally {
            hooks.releaseT1.countDown();
            stopPool(pool);
            RACE.end();
        }
    }

    @Test
    @Timeout(60)
    @DisplayName("proposal confirmation waits for the slot lock before expiry when racing a slot update")
    void confirmSerializesWithSlotUpdateOnDueHold() throws Exception {
        DoctorIds doctor = createDoctor();
        long duePatient = createPatient();
        long proposalPatient = createPatient();
        long slot = createSlot(doctor.doctorId());
        long dueAppointment = insertDueHold(duePatient, doctor.doctorId(), slot);
        long proposal = insertProposal(proposalPatient, doctor, slot);
        RaceHooks hooks = RACE.begin();

        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            Future<Object> t1 = pool.submit(() -> capture(() -> slotService.update(
                    doctor.userId(), slot, new UpdateSlotRequest(null, null, null,
                            null, null, "https://meet.example.test/m3b3b-room", null))));
            assertTrue(hooks.t1EnteredExpiry.await(10, TimeUnit.SECONDS),
                    "T1 must hold the slot lock and enter the shared expiry protocol");
            Future<Object> t2 = pool.submit(() -> capture(() -> proposalService.confirm(
                    proposalPatient, proposal, new ConfirmBookingProposalRequest(true))));
            assertTrue(hooks.t2AttemptedSlotLock.await(10, TimeUnit.SECONDS),
                    "T2 must reach the slot lock");
            assertEquals(1, hooks.expiryCalls.get(),
                    "T2 must not run the shared expiry protocol before it owns the slot lock");

            hooks.releaseT1.countDown();
            Object result1 = await("slot update T1", t1);
            Object result2 = await("proposal confirmation T2", t2);
            assertNoDeadlock("slot update T1", result1);
            assertNoDeadlock("proposal confirmation T2", result2);

            assertTrue(result1 instanceof DoctorSlotResponse, describe(result1));
            assertEquals("https://meet.example.test/m3b3b-room", jdbc.queryForObject(
                    "select meeting_url from availability_slots where id = ?", String.class, slot));
            assertEquals(1L, count("select count(*) from availability_slots where id = ?", slot));
            assertEquals("EXPIRED", appointmentStatus(dueAppointment));
            if (result2 instanceof BookAppointmentResponse booked) {
                assertEquals("PENDING_PAYMENT", appointmentStatus(booked.id()));
                assertEquals(1L, count("select count(*) from appointments where slot_id = ? "
                        + "and status in ('PENDING', 'PENDING_PAYMENT', 'CONFIRMED')", slot));
                assertEquals("CONFIRMED", proposalStatus(proposal));
                assertEquals(booked.id(), proposalAppointmentId(proposal));
            } else {
                assertTrue(isOptimisticConflict(result2), describe(result2));
                assertEquals(0L, count("select count(*) from appointments where slot_id = ? "
                        + "and status in ('PENDING', 'PENDING_PAYMENT', 'CONFIRMED')", slot));
                assertEquals(1L, count("select count(*) from appointments where slot_id = ?", slot));
                assertEquals("DRAFT", proposalStatus(proposal));
                assertNull(proposalAppointmentId(proposal));
            }
        } finally {
            hooks.releaseT1.countDown();
            stopPool(pool);
            RACE.end();
        }
    }

    @Test
    @Timeout(60)
    @DisplayName("proposal confirmation waits for the slot lock before expiry when racing a slot delete")
    void confirmSerializesWithSlotDeleteOnDueHold() throws Exception {
        DoctorIds doctor = createDoctor();
        long duePatient = createPatient();
        long proposalPatient = createPatient();
        long slot = createSlot(doctor.doctorId());
        long dueAppointment = insertDueHold(duePatient, doctor.doctorId(), slot);
        long proposal = insertProposal(proposalPatient, doctor, slot);
        RaceHooks hooks = RACE.begin();

        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            Future<Object> t1 = pool.submit(() -> capture(() -> {
                slotService.delete(doctor.userId(), slot);
                return "DELETED";
            }));
            assertTrue(hooks.t1EnteredExpiry.await(10, TimeUnit.SECONDS),
                    "T1 must hold the slot lock and enter the shared expiry protocol");
            Future<Object> t2 = pool.submit(() -> capture(() -> proposalService.confirm(
                    proposalPatient, proposal, new ConfirmBookingProposalRequest(true))));
            assertTrue(hooks.t2AttemptedSlotLock.await(10, TimeUnit.SECONDS),
                    "T2 must reach the slot lock");
            assertEquals(1, hooks.expiryCalls.get(),
                    "T2 must not run the shared expiry protocol before it owns the slot lock");

            hooks.releaseT1.countDown();
            Object result1 = await("slot delete T1", t1);
            Object result2 = await("proposal confirmation T2", t2);
            assertNoDeadlock("slot delete T1", result1);
            assertNoDeadlock("proposal confirmation T2", result2);

            assertEquals("DELETED", result1, describe(result1));
            assertTrue(result2 instanceof ResourceNotFoundException, describe(result2));

            assertEquals(0L, count("select count(*) from availability_slots where id = ?", slot));
            assertEquals(0L, count("select count(*) from appointments where id = ?", dueAppointment));
            assertEquals(0L, count("select count(*) from appointments where slot_id = ?", slot));
            assertEquals(0L, count("select count(*) from appointments a "
                    + "join availability_slots s on s.id = a.slot_id where a.slot_id is null"));
            assertEquals("DRAFT", proposalStatus(proposal));
            assertNull(proposalAppointmentId(proposal));
            assertNull(jdbc.queryForObject("select slot_id from booking_proposals where id = ?",
                    Long.class, proposal));
        } finally {
            hooks.releaseT1.countDown();
            stopPool(pool);
            RACE.end();
        }
    }

    private static Object capture(Action action) {
        try {
            return action.run();
        } catch (Throwable failure) {
            return failure;
        }
    }

    private static Object await(String label, Future<Object> future) {
        try {
            return future.get(RACE_TIMEOUT_SECONDS, TimeUnit.SECONDS);
        } catch (TimeoutException exception) {
            throw new AssertionError(label + " did not finish in "
                    + RACE_TIMEOUT_SECONDS + "s (lock wait or deadlock)", exception);
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new AssertionError(label + " was interrupted", exception);
        } catch (java.util.concurrent.ExecutionException exception) {
            throw new AssertionError(label + " failed outside capture", exception.getCause());
        }
    }

    private static boolean isOptimisticConflict(Object result) {
        return result instanceof Throwable failure
                && failure.getClass().getSimpleName().contains("OptimisticLockingFailureException");
    }

    private static void assertNoDeadlock(String label, Object result) {
        Throwable current = result instanceof Throwable failure ? failure : null;
        while (current != null) {
            if (current instanceof SQLException sql && "40P01".equals(sql.getSQLState())) {
                throw new AssertionError(label + " hit PostgreSQL deadlock (40P01): " + sql, current);
            }
            if (current.getClass().getSimpleName().contains("Deadlock")) {
                throw new AssertionError(label + " hit a Spring deadlock exception: "
                        + current.getClass().getSimpleName(), current);
            }
            current = current.getCause();
        }
    }

    private static void stopPool(ExecutorService pool) throws InterruptedException {
        pool.shutdownNow();
        assertTrue(pool.awaitTermination(10, TimeUnit.SECONDS), "worker pool must stop");
    }

    private static String describe(Object result) {
        if (result instanceof Throwable failure) {
            return failure.getClass().getName() + ": " + failure.getMessage();
        }
        return String.valueOf(result);
    }

    private String appointmentStatus(long appointmentId) {
        return jdbc.queryForObject("select status from appointments where id = ?",
                String.class, appointmentId);
    }

    private String proposalStatus(long proposalId) {
        return jdbc.queryForObject("select status from booking_proposals where id = ?",
                String.class, proposalId);
    }

    private Long proposalAppointmentId(long proposalId) {
        return jdbc.queryForObject("select appointment_id from booking_proposals where id = ?",
                Long.class, proposalId);
    }

    private long count(String sql, Object... args) {
        return jdbc.queryForObject(sql, Long.class, args);
    }

    private long createAdmin() {
        String suffix = suffix();
        return jdbc.queryForObject(
                "insert into users(email, password_hash, full_name, national_id, role_id) "
                        + "values (?, 'test-hash', 'M3B3B Admin', ?, "
                        + "(select id from roles where name='ADMIN')) returning id",
                Long.class, "m3b3b-admin-" + suffix + "@example.test", nationalId(suffix));
    }

    private long createPatient() {
        String suffix = suffix();
        return jdbc.queryForObject(
                "insert into users(email, password_hash, full_name, national_id, role_id) "
                        + "values (?, 'test-hash', ?, ?, (select id from roles where name='PATIENT')) returning id",
                Long.class, "m3b3b-patient-" + suffix + "@example.test", "M3B3B Patient",
                nationalId(suffix));
    }

    private DoctorIds createDoctor() {
        String suffix = suffix();
        long userId = jdbc.queryForObject(
                "insert into users(email, password_hash, full_name, national_id, role_id) "
                        + "values (?, 'test-hash', ?, ?, (select id from roles where name='DOCTOR')) returning id",
                Long.class, "m3b3b-doctor-" + suffix + "@example.test", "M3B3B Doctor",
                nationalId(suffix));
        long specialtyId = jdbc.queryForObject(
                "insert into specialties(name) values (?) returning id",
                Long.class, "M3B3B Specialty " + suffix);
        long doctorId = jdbc.queryForObject(
                "insert into doctors(user_id, specialty_id, license_number) values (?, ?, ?) returning id",
                Long.class, userId, specialtyId, "M3B3B-LIC-" + suffix);
        jdbc.update("update doctors set verification_status = 'VERIFIED', verified_at = now(), "
                        + "fee_in_person = ?, fee_virtual = ?, is_accepting_bookings = true where id = ?",
                VIRTUAL_FEE, VIRTUAL_FEE, doctorId);
        return new DoctorIds(userId, doctorId, specialtyId);
    }

    private long createSlot(long doctorId) {
        Instant start = NOW.plusSeconds(2 * 86_400L);
        return jdbc.queryForObject(
                "insert into availability_slots(doctor_id, start_at, end_at, session_type_code, "
                        + "meeting_url, is_open) values (?, ?, ?, 'VIRTUAL', null, true) returning id",
                Long.class, doctorId, Timestamp.from(start), Timestamp.from(start.plusSeconds(1800)));
    }

    private long insertDueHold(long patientId, long doctorId, long slotId) {
        Instant start = NOW.plusSeconds(2 * 86_400L);
        return jdbc.queryForObject(
                "insert into appointments(patient_id, doctor_id, slot_id, start_at, end_at, status, "
                        + "session_type_code, price_amount, price_currency, payment_expires_at) "
                        + "values (?, ?, ?, ?, ?, 'PENDING_PAYMENT', 'VIRTUAL', ?, 'IRT', ?) returning id",
                Long.class, patientId, doctorId, slotId, Timestamp.from(start),
                Timestamp.from(start.plusSeconds(1800)), VIRTUAL_FEE,
                Timestamp.from(NOW.minusSeconds(60)));
    }

    private long insertProposal(long patientId, DoctorIds doctor, long slotId) {
        return jdbc.queryForObject(
                "insert into booking_proposals(user_id, specialty_id, doctor_id, slot_id, "
                        + "session_type_code, original_request, status) "
                        + "values (?, ?, ?, ?, 'VIRTUAL', 'M3B3B proposal', 'DRAFT') returning id",
                Long.class, patientId, doctor.specialtyId(), doctor.doctorId(), slotId);
    }

    private static String suffix() {
        return UUID.randomUUID().toString().replace("-", "");
    }

    private static String nationalId(String suffix) {
        long value = Math.floorMod(Long.parseUnsignedLong(suffix.substring(0, 15), 16),
                9_000_000_000L) + 1_000_000_000L;
        return String.format("%010d", value);
    }

    private static String env(String name, String fallback) {
        String value = System.getenv(name);
        return value == null || value.isBlank() ? fallback : value;
    }

    @FunctionalInterface
    private interface Action {
        Object run() throws Exception;
    }

    private record DoctorIds(long userId, long doctorId, long specialtyId) { }

    private static final class RaceHooks {
        final CountDownLatch t1EnteredExpiry = new CountDownLatch(1);
        final CountDownLatch releaseT1 = new CountDownLatch(1);
        final CountDownLatch t2AttemptedSlotLock = new CountDownLatch(1);
        final AtomicInteger expiryCalls = new AtomicInteger();
        final AtomicBoolean t1InExpiry = new AtomicBoolean();
    }

    private static final class RaceCoordinator {
        private volatile RaceHooks hooks;

        RaceHooks begin() {
            RaceHooks next = new RaceHooks();
            hooks = next;
            return next;
        }

        void end() {
            RaceHooks current = hooks;
            hooks = null;
            if (current != null) {
                current.releaseT1.countDown();
            }
        }

        void beforeCandidateSelection() {
            RaceHooks current = hooks;
            if (current == null) {
                return;
            }
            int call = current.expiryCalls.incrementAndGet();
            if (call == 1) {
                current.t1InExpiry.set(true);
                current.t1EnteredExpiry.countDown();
                try {
                    if (!current.releaseT1.await(10, TimeUnit.SECONDS)) {
                        throw new AssertionError("timed out waiting to release T1");
                    }
                } catch (InterruptedException exception) {
                    Thread.currentThread().interrupt();
                    throw new AssertionError("T1 interrupted while paused before expiry", exception);
                }
            }
        }

        void onSlotLockAttempt() {
            RaceHooks current = hooks;
            if (current != null && current.t1InExpiry.get()) {
                current.t2AttemptedSlotLock.countDown();
            }
        }
    }

    private static final class DelegatingRepositoryHandler implements InvocationHandler {
        private final Object target;
        private final Class<?> repositoryType;

        DelegatingRepositoryHandler(Object target, Class<?> repositoryType) {
            this.target = target;
            this.repositoryType = repositoryType;
        }

        @Override
        public Object invoke(Object proxy, Method method, Object[] args) throws Throwable {
            if (repositoryType == AppointmentRepository.class
                    && method.getName().equals("findExpiryCandidateIds")
                    && method.getParameterCount() == 4) {
                RACE.beforeCandidateSelection();
            }
            if (repositoryType == AvailabilitySlotRepository.class
                    && method.getName().equals("findByIdForUpdate")
                    && method.getParameterCount() == 1) {
                RACE.onSlotLockAttempt();
            }
            try {
                return method.invoke(target, args);
            } catch (InvocationTargetException exception) {
                throw exception.getCause();
            }
        }
    }

    private static Object wrapRepository(Object bean, Class<?> repositoryType) {
        if (Proxy.isProxyClass(bean.getClass())
                && Proxy.getInvocationHandler(bean) instanceof DelegatingRepositoryHandler) {
            return bean;
        }
        return Proxy.newProxyInstance(repositoryType.getClassLoader(), new Class<?>[]{repositoryType},
                new DelegatingRepositoryHandler(bean, repositoryType));
    }

    @TestConfiguration
    static class RaceHookConfig {
        @Bean
        RaceCoordinator raceCoordinator() {
            return RACE;
        }

        @Bean
        static BeanPostProcessor raceRepositoryPostProcessor() {
            return new BeanPostProcessor() {
                @Override
                public Object postProcessAfterInitialization(Object bean, String beanName) {
                    if (bean instanceof AppointmentRepository) {
                        return wrapRepository(bean, AppointmentRepository.class);
                    }
                    if (bean instanceof AvailabilitySlotRepository) {
                        return wrapRepository(bean, AvailabilitySlotRepository.class);
                    }
                    return bean;
                }
            };
        }
    }

    @TestConfiguration
    static class FixedClockConfig {
        @Bean
        @Primary
        Clock fixedClock() {
            return Clock.fixed(NOW, ZoneOffset.UTC);
        }
    }
}
