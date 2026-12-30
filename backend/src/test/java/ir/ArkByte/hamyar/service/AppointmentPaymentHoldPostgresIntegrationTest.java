package ir.ArkByte.hamyar.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.UUID;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Verifies V39 appointment payment-hold constraints against a real PostgreSQL database
 * (V40 extends the audit trigger guards and V41 adds the expiry notification column and index;
 * neither changes these constraints).
 * Enabled only when HAMYAR_PG_TEST_URL points to a disposable test database.
 */
@DataJpaTest(properties = {
        "spring.flyway.enabled=true",
        "spring.jpa.hibernate.ddl-auto=validate"
})
@Transactional(propagation = Propagation.NOT_SUPPORTED)
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
@EnabledIfEnvironmentVariable(named = "HAMYAR_PG_TEST_URL", matches = "jdbc:postgresql:.*")
class AppointmentPaymentHoldPostgresIntegrationTest {

    private static final Instant BASE = Instant.parse("2035-06-01T10:00:00Z");
    private static final BigDecimal PRICE = new BigDecimal("100000.00");

    @DynamicPropertySource
    static void postgresProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", () -> System.getenv("HAMYAR_PG_TEST_URL"));
        registry.add("spring.datasource.username", () -> env("HAMYAR_PG_TEST_USERNAME", "postgres"));
        registry.add("spring.datasource.password", () -> env("HAMYAR_PG_TEST_PASSWORD", ""));
        registry.add("spring.datasource.driver-class-name", () -> "org.postgresql.Driver");
    }

    @Autowired private JdbcTemplate jdbc;
    @Autowired private Flyway flyway;

    @Test
    void pendingPaymentHoldsSlotAndDatabaseConstraintsStayCompatibleWithLegacyRows() {
        assertEquals(0, flyway.info().pending().length,
                "all PostgreSQL migrations must be applied before checking the constraints");
        assertNotNull(flyway.info().current(), "Flyway must report an applied schema version");
        flyway.validate();

        assertConstraintDefinitions();

        assertLegacyRowsRemainValid();

        long patient = createPatient();
        long doctor = createDoctor();
        Slot slot = createSlot(doctor, BASE, BASE.plusSeconds(1800), true);

        assertThrows(DataAccessException.class, () -> insertAppointment(patient, doctor, slot,
                "PENDING_PAYMENT", PRICE, null, null),
                "PENDING_PAYMENT without payment_expires_at must be rejected");
        assertThrows(DataAccessException.class, () -> insertAppointment(patient, doctor, slot,
                "PENDING_PAYMENT", null, BASE.plusSeconds(900), null),
                "PENDING_PAYMENT without price_amount must be rejected");

        long first = insertAppointment(patient, doctor, slot, "PENDING_PAYMENT", PRICE,
                BASE.plusSeconds(900), null);
        long otherPatient = createPatient();
        assertThrows(DataAccessException.class, () -> insertAppointment(otherPatient, doctor, slot,
                "PENDING_PAYMENT", PRICE, BASE.plusSeconds(900), null),
                "two active appointments on one slot must be rejected");

        jdbc.update("update appointments set status='EXPIRED' where id=?", first);
        long afterExpired = insertAppointment(otherPatient, doctor, slot, "PENDING_PAYMENT", PRICE,
                BASE.plusSeconds(900), null);
        assertNotNull(afterExpired);
        jdbc.update("update appointments set status='CANCELLED', cancelled_at=now() where id=?", afterExpired);
        long afterCancelled = insertAppointment(patient, doctor, slot, "PENDING_PAYMENT", PRICE,
                BASE.plusSeconds(900), null);
        assertNotNull(afterCancelled);

        assertDoctorOverlapRejected();
        assertPatientOverlapRejected();
    }

    @Test
    void doctorFeeChangesAreAuditedWithOldAndNewValues() {
        long doctor = createDoctor();

        jdbc.update("update doctors set fee_in_person = 100000, fee_virtual = 200000 where id = ?",
                doctor);
        jdbc.update("update doctors set fee_in_person = 150000 where id = ?", doctor);

        BigDecimal oldFee = jdbc.queryForObject(
                "select (old_data->>'fee_in_person')::numeric from audit_logs "
                        + "where table_name = 'doctors' and record_id = ? order by id desc limit 1",
                BigDecimal.class, doctor);
        BigDecimal newFee = jdbc.queryForObject(
                "select (new_data->>'fee_in_person')::numeric from audit_logs "
                        + "where table_name = 'doctors' and record_id = ? order by id desc limit 1",
                BigDecimal.class, doctor);
        String action = jdbc.queryForObject(
                "select action from audit_logs where table_name = 'doctors' and record_id = ? "
                        + "order by id desc limit 1", String.class, doctor);

        assertEquals(0, new BigDecimal("100000").compareTo(oldFee));
        assertEquals(0, new BigDecimal("150000").compareTo(newFee));
        assertEquals("UPDATE", action);
    }

    private void assertConstraintDefinitions() {
        String status = constraintDef("ck_appointments_status");
        assertTrue(status.contains("PENDING_PAYMENT"), status);
        assertTrue(status.contains("EXPIRED"), status);

        String hold = constraintDef("ck_appointments_pending_payment_hold");
        assertTrue(hold.contains("PENDING_PAYMENT"), hold);
        assertTrue(hold.contains("payment_expires_at"), hold);
        assertTrue(hold.contains("price_amount"), hold);

        String doctorOverlap = constraintDef("ex_appt_no_doctor_overlap");
        assertTrue(doctorOverlap.contains("PENDING_PAYMENT"), doctorOverlap);
        String patientOverlap = constraintDef("ex_appt_no_patient_overlap");
        assertTrue(patientOverlap.contains("PENDING_PAYMENT"), patientOverlap);

        String activeSlot = jdbc.queryForObject(
                "select indexdef from pg_indexes where indexname='uq_appt_active_slot'", String.class);
        assertTrue(activeSlot.contains("UNIQUE"), activeSlot);
        assertTrue(activeSlot.contains("PENDING_PAYMENT"), activeSlot);

        String dueIndex = jdbc.queryForObject(
                "select indexdef from pg_indexes where indexname='ix_appt_payment_due'", String.class);
        assertTrue(dueIndex.contains("payment_expires_at"), dueIndex);
        assertTrue(dueIndex.contains("PENDING_PAYMENT"), dueIndex);
    }

    private void assertLegacyRowsRemainValid() {
        long patient = createPatient();
        long doctor = createDoctor();
        String[] statuses = {"PENDING", "CONFIRMED", "CANCELLED", "COMPLETED"};
        for (int index = 0; index < statuses.length; index++) {
            Instant start = BASE.plusSeconds(index * 86_400L);
            Slot slot = createSlot(doctor, start, start.plusSeconds(1800), true);
            String status = statuses[index];
            long id = insertAppointment(patient, doctor, slot, status, null, null,
                    "CANCELLED".equals(status) ? Instant.now() : null);
            assertTrue(id > 0);
            assertNull(jdbc.queryForObject(
                    "select payment_expires_at from appointments where id=?", Timestamp.class, id),
                    "legacy " + status + " row must keep payment_expires_at NULL");
        }
        assertEquals(4L, jdbc.queryForObject(
                "select count(*) from appointments where patient_id=? and status in "
                        + "('PENDING','CONFIRMED','CANCELLED','COMPLETED')",
                Long.class, patient));
    }

    private void assertDoctorOverlapRejected() {
        long doctor = createDoctor();
        long patientOne = createPatient();
        long patientTwo = createPatient();
        Slot openSlot = createSlot(doctor, BASE.plusSeconds(2 * 86_400L),
                BASE.plusSeconds(2 * 86_400L + 1800), true);
        Slot closedSlot = createSlot(doctor, BASE.plusSeconds(2 * 86_400L),
                BASE.plusSeconds(2 * 86_400L + 1800), false);
        long first = insertAppointment(patientOne, doctor, openSlot, "PENDING_PAYMENT", PRICE,
                BASE.plusSeconds(900), null);
        assertThrows(DataAccessException.class, () -> insertAppointment(patientTwo, doctor, closedSlot,
                "PENDING_PAYMENT", PRICE, BASE.plusSeconds(900), null),
                "overlapping PENDING_PAYMENT appointments for one doctor must be rejected");
        jdbc.update("update appointments set status='EXPIRED' where id=?", first);
        long second = insertAppointment(patientTwo, doctor, closedSlot, "PENDING_PAYMENT", PRICE,
                BASE.plusSeconds(900), null);
        assertNotNull(second);
    }

    private void assertPatientOverlapRejected() {
        long patient = createPatient();
        long firstDoctor = createDoctor();
        long secondDoctor = createDoctor();
        Instant start = BASE.plusSeconds(3 * 86_400L);
        Slot firstSlot = createSlot(firstDoctor, start, start.plusSeconds(1800), true);
        Slot secondSlot = createSlot(secondDoctor, start, start.plusSeconds(1800), true);
        insertAppointment(patient, firstDoctor, firstSlot, "PENDING_PAYMENT", PRICE,
                BASE.plusSeconds(900), null);
        assertThrows(DataAccessException.class, () -> insertAppointment(patient, secondDoctor, secondSlot,
                "PENDING_PAYMENT", PRICE, BASE.plusSeconds(900), null),
                "overlapping PENDING_PAYMENT appointments for one patient must be rejected");
    }

    private String constraintDef(String name) {
        return jdbc.queryForObject(
                "select pg_get_constraintdef(oid) from pg_constraint where conname=?", String.class, name);
    }

    private long createPatient() {
        String suffix = suffix();
        return jdbc.queryForObject(
                "insert into users(email, password_hash, full_name, national_id, role_id) "
                        + "values (?, 'test-hash', ?, ?, (select id from roles where name='PATIENT')) returning id",
                Long.class, "hold-patient-" + suffix + "@example.test", "Hold Patient",
                nationalId(suffix));
    }

    private long createDoctor() {
        String suffix = suffix();
        long userId = jdbc.queryForObject(
                "insert into users(email, password_hash, full_name, national_id, role_id) "
                        + "values (?, 'test-hash', ?, ?, (select id from roles where name='DOCTOR')) returning id",
                Long.class, "hold-doctor-" + suffix + "@example.test", "Hold Doctor",
                nationalId(suffix));
        long specialtyId = jdbc.queryForObject(
                "insert into specialties(name) values (?) returning id",
                Long.class, "Hold Specialty " + suffix);
        return jdbc.queryForObject(
                "insert into doctors(user_id, specialty_id, license_number) values (?, ?, ?) returning id",
                Long.class, userId, specialtyId, "HOLD-LIC-" + suffix);
    }

    private Slot createSlot(long doctorId, Instant start, Instant end, boolean open) {
        long id = jdbc.queryForObject(
                "insert into availability_slots(doctor_id, start_at, end_at, session_type_code, "
                        + "meeting_url, is_open) values (?, ?, ?, 'VIRTUAL', ?, ?) returning id",
                Long.class, doctorId, Timestamp.from(start), Timestamp.from(end),
                "https://example.test/hold/" + UUID.randomUUID(), open);
        return new Slot(id, start, end);
    }

    private long insertAppointment(long patientId, long doctorId, Slot slot, String status,
                                   BigDecimal price, Instant expiresAt, Instant cancelledAt) {
        return jdbc.queryForObject(
                "insert into appointments(patient_id, doctor_id, slot_id, start_at, end_at, status, "
                        + "session_type_code, price_amount, price_currency, payment_expires_at, cancelled_at) "
                        + "values (?, ?, ?, ?, ?, ?, 'VIRTUAL', ?, 'IRT', ?, ?) returning id",
                Long.class, patientId, doctorId, slot.id(), Timestamp.from(slot.start()),
                Timestamp.from(slot.end()), status, price,
                expiresAt == null ? null : Timestamp.from(expiresAt),
                cancelledAt == null ? null : Timestamp.from(cancelledAt));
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

    private record Slot(long id, Instant start, Instant end) { }
}
