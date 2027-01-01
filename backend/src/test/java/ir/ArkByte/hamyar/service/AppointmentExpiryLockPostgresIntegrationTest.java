package ir.ArkByte.hamyar.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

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
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.BiConsumer;
import java.util.function.Consumer;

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
import org.springframework.dao.DataAccessException;
import org.springframework.data.domain.PageRequest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import ir.ArkByte.hamyar.appointment.api.dto.BookAppointmentRequest;
import ir.ArkByte.hamyar.appointment.api.dto.BookAppointmentResponse;
import ir.ArkByte.hamyar.appointment.api.dto.UpdateBookingProposalRequest;
import ir.ArkByte.hamyar.appointment.domain.ConsultationType;
import ir.ArkByte.hamyar.appointment.repository.AppointmentRepository;
import ir.ArkByte.hamyar.appointment.service.AppointmentExpiryLockService;
import ir.ArkByte.hamyar.appointment.service.AppointmentService;
import ir.ArkByte.hamyar.appointment.service.BookingProposalService;
import ir.ArkByte.hamyar.auth.otp.OtpService;
import ir.ArkByte.hamyar.auth.service.AccessTokenStore;
import ir.ArkByte.hamyar.common.exception.ConflictException;
import ir.ArkByte.hamyar.doctor.api.dto.UpdateSlotRequest;
import ir.ArkByte.hamyar.doctor.service.AvailabilitySlotService;
import ir.ArkByte.hamyar.payment.gateway.PaymentGateway;

/**
 * Real PostgreSQL proofs for the shared appointment-expiry lock protocol (M3-B4-B). Each scenario
 * contends two independent transactions on overlapping due-hold candidate sets and either starts
 * them at a lock barrier or pauses one after its ordered {@code SELECT ... FOR UPDATE}. A test-only
 * repository proxy records the ordered lock requests and synchronizes the transactions; a short
 * {@code lock_timeout} bounds unexpected waits.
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
@Import({AppointmentExpiryLockPostgresIntegrationTest.FixedClockConfig.class,
        AppointmentExpiryLockPostgresIntegrationTest.RaceHookConfig.class})
class AppointmentExpiryLockPostgresIntegrationTest {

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
    @Autowired private AppointmentExpiryLockService appointmentExpiryLockService;
    @Autowired private PlatformTransactionManager transactionManager;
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
    @DisplayName("two concurrent bookings on different slots with the same patient expire shared due holds without deadlock")
    void concurrentBookingsSamePatientDifferentSlots() throws Exception {
        RACE.reset();
        DoctorIds doctor = createDoctor();
        long patient = createPatient();
        long slotOne = createSlot(doctor.doctorId(), NOW.plusSeconds(2 * 86_400L));
        long slotTwo = createSlot(doctor.doctorId(), NOW.plusSeconds(3 * 86_400L));
        long holdOne = insertDueHold(patient, doctor.doctorId(), slotOne, NOW.plusSeconds(2 * 86_400L));
        long holdTwo = insertDueHold(patient, doctor.doctorId(), slotTwo, NOW.plusSeconds(3 * 86_400L));
        armLockBarrier();

        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            Future<Object> t1 = pool.submit(() -> capture(() -> appointmentService.book(patient,
                    new BookAppointmentRequest(doctor.doctorId(), slotOne, ConsultationType.VIRTUAL,
                            null, null))));
            Future<Object> t2 = pool.submit(() -> capture(() -> appointmentService.book(patient,
                    new BookAppointmentRequest(doctor.doctorId(), slotTwo, ConsultationType.VIRTUAL,
                            null, null))));

            Object result1 = await("booking T1", t1);
            Object result2 = await("booking T2", t2);
            assertNoDeadlock("booking T1", result1);
            assertNoDeadlock("booking T2", result2);
            assertTrue(result1 instanceof BookAppointmentResponse, describe(result1));
            assertTrue(result2 instanceof BookAppointmentResponse, describe(result2));

            assertEquals("EXPIRED", status(holdOne));
            assertEquals("EXPIRED", status(holdTwo));
            assertEquals(1L, count("select count(*) from appointments where slot_id = ? "
                    + "and status = 'PENDING_PAYMENT'", slotOne));
            assertEquals(1L, count("select count(*) from appointments where slot_id = ? "
                    + "and status = 'PENDING_PAYMENT'", slotTwo));
        } finally {
            stopPool(pool);
            RACE.reset();
        }
    }

    @Test
    @Timeout(60)
    @DisplayName("slot-specific expiry and patient-wide expiry expire their union without deadlock")
    void slotExpiryVersusPatientExpiry() throws Exception {
        RACE.reset();
        DoctorIds doctor = createDoctor();
        long patient = createPatient();
        long slotOne = createSlot(doctor.doctorId(), NOW.plusSeconds(2 * 86_400L));
        long slotTwo = createSlot(doctor.doctorId(), NOW.plusSeconds(3 * 86_400L));
        long sharedHold = insertDueHold(patient, doctor.doctorId(), slotOne, NOW.plusSeconds(2 * 86_400L));
        long patientHold = insertDueHold(patient, doctor.doctorId(), slotTwo, NOW.plusSeconds(3 * 86_400L));
        armLockBarrier();

        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            Future<Object> t1 = pool.submit(() -> capture(() -> slotService.update(
                    doctor.userId(), slotOne, new UpdateSlotRequest(null, null, null, null, null, null, null))));
            Future<Object> t2 = pool.submit(() -> capture(() -> appointmentService.listOwn(
                    patient, null, null, null, PageRequest.of(0, 20))));

            Object result1 = await("slot update T1", t1);
            Object result2 = await("patient list T2", t2);
            assertNoDeadlock("slot update T1", result1);
            assertNoDeadlock("patient list T2", result2);
            assertNotNull(result1, describe(result1));
            assertNotNull(result2, describe(result2));

            assertEquals("EXPIRED", status(sharedHold));
            assertEquals("EXPIRED", status(patientHold));
            assertEquals(1L, count("select count(*) from availability_slots where id = ?", slotOne));
            assertEquals(1L, count("select count(*) from appointments where slot_id = ?", slotOne));
            assertEquals(0L, count("select count(*) from appointments where slot_id = ? "
                    + "and status = 'PENDING_PAYMENT'", slotOne));
        } finally {
            stopPool(pool);
            RACE.reset();
        }
    }

    @Test
    @Timeout(60)
    @DisplayName("patient-wide expiry and doctor-wide expiry expire their union without deadlock")
    void patientExpiryVersusDoctorExpiry() throws Exception {
        RACE.reset();
        DoctorIds doctor = createDoctor();
        DoctorIds otherDoctor = createDoctor();
        long patient = createPatient();
        long otherPatient = createPatient();
        long sharedSlot = createSlot(doctor.doctorId(), NOW.plusSeconds(2 * 86_400L));
        long doctorOnlySlot = createSlot(doctor.doctorId(), NOW.plusSeconds(3 * 86_400L));
        long patientOnlySlot = createSlot(otherDoctor.doctorId(), NOW.plusSeconds(4 * 86_400L));
        long sharedHold = insertDueHold(patient, doctor.doctorId(), sharedSlot,
                NOW.plusSeconds(2 * 86_400L));
        long doctorHold = insertDueHold(otherPatient, doctor.doctorId(), doctorOnlySlot,
                NOW.plusSeconds(3 * 86_400L));
        long patientHold = insertDueHold(patient, otherDoctor.doctorId(), patientOnlySlot,
                NOW.plusSeconds(4 * 86_400L));
        armLockBarrier();

        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            Future<Object> t1 = pool.submit(() -> capture(() -> appointmentService.listOwn(
                    patient, null, null, null, PageRequest.of(0, 20))));
            Future<Object> t2 = pool.submit(() -> capture(() -> appointmentService.listForDoctor(
                    doctor.userId(), null, null, null, PageRequest.of(0, 20))));

            Object result1 = await("patient list T1", t1);
            Object result2 = await("doctor list T2", t2);
            assertNoDeadlock("patient list T1", result1);
            assertNoDeadlock("doctor list T2", result2);
            assertNotNull(result1, describe(result1));
            assertNotNull(result2, describe(result2));

            assertEquals("EXPIRED", status(sharedHold));
            assertEquals("EXPIRED", status(doctorHold));
            assertEquals("EXPIRED", status(patientHold));
        } finally {
            stopPool(pool);
            RACE.reset();
        }
    }

    @Test
    @Timeout(60)
    @DisplayName("proposal update and booking contend on the same due holds without deadlock")
    void proposalUpdateVersusBooking() throws Exception {
        RACE.reset();
        DoctorIds doctor = createDoctor();
        long patient = createPatient();
        long otherPatient = createPatient();
        long targetSlot = createSlot(doctor.doctorId(), NOW.plusSeconds(2 * 86_400L));
        long originalSlot = createSlot(doctor.doctorId(), NOW.plusSeconds(3 * 86_400L));
        long dueHold = insertDueHold(patient, doctor.doctorId(), targetSlot,
                NOW.plusSeconds(2 * 86_400L));
        long proposalId = insertProposal(patient, doctor, originalSlot);
        armLockBarrier();

        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            Future<Object> t1 = pool.submit(() -> capture(() -> proposalService.update(patient,
                    proposalId, new UpdateBookingProposalRequest(null, targetSlot, null))));
            Future<Object> t2 = pool.submit(() -> capture(() -> appointmentService.book(otherPatient,
                    new BookAppointmentRequest(doctor.doctorId(), targetSlot,
                            ConsultationType.VIRTUAL, null, null))));

            Object result1 = await("proposal update T1", t1);
            Object result2 = await("booking T2", t2);
            assertNoDeadlock("proposal update T1", result1);
            assertNoDeadlock("booking T2", result2);
            assertTrue(result2 instanceof BookAppointmentResponse, describe(result2));
            boolean updateSucceeded = !(result1 instanceof Throwable);
            if (!updateSucceeded) {
                assertTrue(result1 instanceof ConflictException conflict
                        && "BIZ-002".equals(conflict.getCode()), describe(result1));
            }

            assertEquals("EXPIRED", status(dueHold));
            assertEquals(1L, count("select count(*) from appointments where slot_id = ? "
                    + "and status = 'PENDING_PAYMENT'", targetSlot));
            assertEquals(otherPatient, count("select patient_id from appointments where slot_id = ? "
                    + "and status = 'PENDING_PAYMENT'", targetSlot));
            assertEquals("DRAFT", jdbc.queryForObject(
                    "select status from booking_proposals where id = ?", String.class, proposalId));
            Long proposalSlot = jdbc.queryForObject(
                    "select slot_id from booking_proposals where id = ?", Long.class, proposalId);
            assertEquals(updateSucceeded ? Long.valueOf(targetSlot) : Long.valueOf(originalSlot),
                    proposalSlot);
        } finally {
            stopPool(pool);
            RACE.reset();
        }
    }

    @Test
    @Timeout(60)
    @DisplayName("list-path expiry and booking expire their union without deadlock")
    void listExpiryVersusBooking() throws Exception {
        RACE.reset();
        DoctorIds doctor = createDoctor();
        long patient = createPatient();
        long otherPatient = createPatient();
        long targetSlot = createSlot(doctor.doctorId(), NOW.plusSeconds(2 * 86_400L));
        long patientOnlySlot = createSlot(doctor.doctorId(), NOW.plusSeconds(3 * 86_400L));
        long sharedHold = insertDueHold(patient, doctor.doctorId(), targetSlot,
                NOW.plusSeconds(2 * 86_400L));
        long patientHold = insertDueHold(patient, doctor.doctorId(), patientOnlySlot,
                NOW.plusSeconds(3 * 86_400L));
        armLockBarrier();

        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            Future<Object> t1 = pool.submit(() -> capture(() -> appointmentService.listOwn(
                    patient, null, null, null, PageRequest.of(0, 20))));
            Future<Object> t2 = pool.submit(() -> capture(() -> appointmentService.book(otherPatient,
                    new BookAppointmentRequest(doctor.doctorId(), targetSlot,
                            ConsultationType.VIRTUAL, null, null))));

            Object result1 = await("list T1", t1);
            Object result2 = await("booking T2", t2);
            assertNoDeadlock("list T1", result1);
            assertNoDeadlock("booking T2", result2);
            assertNotNull(result1, describe(result1));
            assertTrue(result2 instanceof BookAppointmentResponse, describe(result2));

            assertEquals("EXPIRED", status(sharedHold));
            assertEquals("EXPIRED", status(patientHold));
            assertEquals(1L, count("select count(*) from appointments where slot_id = ? "
                    + "and status = 'PENDING_PAYMENT' and patient_id = ?", targetSlot, otherPatient));
        } finally {
            stopPool(pool);
            RACE.reset();
        }
    }

    @Test
    @Timeout(60)
    @DisplayName("candidate rows are locked in ascending id order and rechecked under the held locks")
    void candidatesLockedInAscendingOrderWithRealRowLocks() throws Exception {
        RACE.reset();
        DoctorIds doctor = createDoctor();
        long patient = createPatient();
        long otherPatient = createPatient();
        long slotOne = createSlot(doctor.doctorId(), NOW.plusSeconds(2 * 86_400L));
        long slotTwo = createSlot(doctor.doctorId(), NOW.plusSeconds(3 * 86_400L));
        long slotThree = createSlot(doctor.doctorId(), NOW.plusSeconds(4 * 86_400L));
        long firstHold = insertDueHold(patient, doctor.doctorId(), slotOne,
                NOW.plusSeconds(2 * 86_400L));
        long secondHold = insertDueHold(patient, doctor.doctorId(), slotTwo,
                NOW.plusSeconds(3 * 86_400L));
        long unaffectedHold = insertDueHold(otherPatient, doctor.doctorId(), slotThree,
                NOW.plusSeconds(4 * 86_400L));
        long firstVersion = version(firstHold);
        long secondVersion = version(secondHold);

        CountDownLatch t1Locked = new CountDownLatch(1);
        CountDownLatch releaseT1 = new CountDownLatch(1);
        CountDownLatch t2BeforeLock = new CountDownLatch(1);
        CountDownLatch t2AfterLock = new CountDownLatch(1);
        AtomicInteger beforeCalls = new AtomicInteger();
        AtomicInteger afterCalls = new AtomicInteger();
        RACE.beforeLock = ids -> {
            if (beforeCalls.incrementAndGet() == 2) {
                t2BeforeLock.countDown();
            }
        };
        RACE.afterLock = (ids, locked) -> {
            if (afterCalls.incrementAndGet() == 1) {
                t1Locked.countDown();
                if (!awaitLatch(releaseT1, "T1 release")) {
                    throw new AssertionError("timed out waiting to release T1");
                }
            } else {
                t2AfterLock.countDown();
            }
        };

        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            Future<Object> t1 = pool.submit(() -> capture(() -> new TransactionTemplate(
                    transactionManager).execute(status -> appointmentExpiryLockService.expireDue(
                            slotOne, null, null, NOW))));
            assertTrue(t1Locked.await(10, TimeUnit.SECONDS),
                    "T1 must hold the candidate row locks");
            Future<Object> t2 = pool.submit(() -> capture(() -> new TransactionTemplate(
                    transactionManager).execute(status -> appointmentExpiryLockService.expireDue(
                            null, patient, null, NOW))));
            assertTrue(t2BeforeLock.await(10, TimeUnit.SECONDS),
                    "T2 must reach the ordered lock step");

            assertRowLockedByOtherTransaction(firstHold);
            assertEquals(1L, t2AfterLock.getCount(),
                    "T2 must not pass the lock query while T1 holds the candidate row lock");

            releaseT1.countDown();
            Object result1 = await("expiry T1", t1);
            Object result2 = await("expiry T2", t2);
            assertNoDeadlock("expiry T1", result1);
            assertNoDeadlock("expiry T2", result2);
            assertEquals(1, result1, describe(result1));
            assertEquals(1, result2, describe(result2));

            assertEquals("EXPIRED", status(firstHold));
            assertEquals("EXPIRED", status(secondHold));
            assertEquals("PENDING_PAYMENT", status(unaffectedHold));
            assertEquals(firstVersion + 1, version(firstHold), "shared row increments version once");
            assertEquals(secondVersion + 1, version(secondHold));
            assertTrue(updatedAtEquals(firstHold, NOW));
            assertTrue(updatedAtEquals(secondHold, NOW));

            assertEquals(2, RACE.lockRequests.size());
            for (List<Long> request : RACE.lockRequests) {
                List<Long> sorted = new ArrayList<>(request);
                sorted.sort(Long::compareTo);
                assertEquals(sorted, request, "lock query must request ids in ascending order");
            }
            assertEquals(List.of(firstHold), RACE.lockRequests.get(0));
            assertEquals(List.of(firstHold, secondHold), RACE.lockRequests.get(1));
            for (List<Long> result : RACE.lockResults) {
                List<Long> sorted = new ArrayList<>(result);
                sorted.sort(Long::compareTo);
                assertEquals(sorted, result, "locked ids must come back in ascending order");
            }
        } finally {
            releaseT1.countDown();
            stopPool(pool);
            RACE.reset();
        }
    }

    private static void armLockBarrier() {
        CountDownLatch barrier = new CountDownLatch(2);
        RACE.beforeLock = ids -> {
            barrier.countDown();
            if (!awaitLatch(barrier, "lock barrier")) {
                throw new AssertionError("both transactions must reach the ordered lock step");
            }
        };
    }

    private static boolean awaitLatch(CountDownLatch latch, String label) {
        try {
            return latch.await(10, TimeUnit.SECONDS);
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new AssertionError(label + " interrupted", exception);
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

    private static void assertNoDeadlock(String label, Object result) {
        Throwable current = result instanceof Throwable failure ? failure : null;
        while (current != null) {
            if (current instanceof SQLException sql
                    && ("40P01".equals(sql.getSQLState()) || "55P03".equals(sql.getSQLState()))) {
                throw new AssertionError(label + " hit PostgreSQL lock failure ("
                        + sql.getSQLState() + "): " + sql, current);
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

    private void assertRowLockedByOtherTransaction(long appointmentId) {
        DataAccessException failure = assertThrows(DataAccessException.class,
                () -> jdbc.queryForObject(
                        "select id from appointments where id = ? for update nowait",
                        Long.class, appointmentId));
        boolean lockNotAvailable = false;
        Throwable current = failure;
        while (current != null) {
            if (current instanceof SQLException sql && "55P03".equals(sql.getSQLState())) {
                lockNotAvailable = true;
                break;
            }
            current = current.getCause();
        }
        assertTrue(lockNotAvailable, "expected PostgreSQL lock_not_available (55P03), got: " + failure);
    }

    private String status(long appointmentId) {
        return jdbc.queryForObject("select status from appointments where id = ?",
                String.class, appointmentId);
    }

    private long version(long appointmentId) {
        return jdbc.queryForObject("select version from appointments where id = ?",
                Long.class, appointmentId);
    }

    private boolean updatedAtEquals(long appointmentId, Instant expected) {
        return Boolean.TRUE.equals(jdbc.queryForObject(
                "select updated_at = ? from appointments where id = ?",
                Boolean.class, Timestamp.from(expected), appointmentId));
    }

    private long count(String sql, Object... args) {
        return jdbc.queryForObject(sql, Long.class, args);
    }

    private long createAdmin() {
        String suffix = suffix();
        return jdbc.queryForObject(
                "insert into users(email, password_hash, full_name, national_id, role_id) "
                        + "values (?, 'test-hash', 'M3B4B Admin', ?, "
                        + "(select id from roles where name='ADMIN')) returning id",
                Long.class, "m3b4b-admin-" + suffix + "@example.test", nationalId(suffix));
    }

    private long createPatient() {
        String suffix = suffix();
        return jdbc.queryForObject(
                "insert into users(email, password_hash, full_name, national_id, role_id) "
                        + "values (?, 'test-hash', ?, ?, (select id from roles where name='PATIENT')) returning id",
                Long.class, "m3b4b-patient-" + suffix + "@example.test", "M3B4B Patient",
                nationalId(suffix));
    }

    private DoctorIds createDoctor() {
        String suffix = suffix();
        long userId = jdbc.queryForObject(
                "insert into users(email, password_hash, full_name, national_id, role_id) "
                        + "values (?, 'test-hash', ?, ?, (select id from roles where name='DOCTOR')) returning id",
                Long.class, "m3b4b-doctor-" + suffix + "@example.test", "M3B4B Doctor",
                nationalId(suffix));
        long specialtyId = jdbc.queryForObject(
                "insert into specialties(name) values (?) returning id",
                Long.class, "M3B4B Specialty " + suffix);
        long doctorId = jdbc.queryForObject(
                "insert into doctors(user_id, specialty_id, license_number) values (?, ?, ?) returning id",
                Long.class, userId, specialtyId, "M3B4B-LIC-" + suffix);
        jdbc.update("update doctors set verification_status = 'VERIFIED', verified_at = now(), "
                        + "fee_in_person = ?, fee_virtual = ?, is_accepting_bookings = true where id = ?",
                VIRTUAL_FEE, VIRTUAL_FEE, doctorId);
        return new DoctorIds(userId, doctorId, specialtyId);
    }

    private long createSlot(long doctorId, Instant start) {
        return jdbc.queryForObject(
                "insert into availability_slots(doctor_id, start_at, end_at, session_type_code, "
                        + "meeting_url, is_open) values (?, ?, ?, 'VIRTUAL', null, true) returning id",
                Long.class, doctorId, Timestamp.from(start), Timestamp.from(start.plusSeconds(1800)));
    }

    private long insertDueHold(long patientId, long doctorId, long slotId, Instant start) {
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
                        + "values (?, ?, ?, ?, 'VIRTUAL', 'M3B4B proposal', 'DRAFT') returning id",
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

    private static final class RaceCoordinator {
        private volatile Consumer<List<Long>> beforeLock = ids -> { };
        private volatile BiConsumer<List<Long>, List<Long>> afterLock = (ids, locked) -> { };
        final List<List<Long>> lockRequests = new CopyOnWriteArrayList<>();
        final List<List<Long>> lockResults = new CopyOnWriteArrayList<>();

        void reset() {
            beforeLock = ids -> { };
            afterLock = (ids, locked) -> { };
            lockRequests.clear();
            lockResults.clear();
        }

        void onBeforeLock(List<Long> ids) {
            List<Long> copy = List.copyOf(ids);
            lockRequests.add(copy);
            beforeLock.accept(copy);
        }

        void onAfterLock(List<Long> ids, List<Long> locked) {
            List<Long> copy = List.copyOf(locked);
            lockResults.add(copy);
            afterLock.accept(List.copyOf(ids), copy);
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
        @SuppressWarnings("unchecked")
        public Object invoke(Object proxy, Method method, Object[] args) throws Throwable {
            boolean lockCall = repositoryType == AppointmentRepository.class
                    && method.getName().equals("lockByIdsInOrder");
            List<Long> ids = null;
            if (lockCall) {
                ids = (List<Long>) args[0];
                RACE.onBeforeLock(ids);
            }
            Object result;
            try {
                result = method.invoke(target, args);
            } catch (InvocationTargetException exception) {
                throw exception.getCause();
            }
            if (lockCall) {
                RACE.onAfterLock(ids, (List<Long>) result);
            }
            return result;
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
