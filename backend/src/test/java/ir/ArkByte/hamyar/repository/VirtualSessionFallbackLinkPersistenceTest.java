package ir.ArkByte.hamyar.repository;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.sql.Timestamp;
import java.time.Instant;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;

import ir.ArkByte.hamyar.appointment.domain.Appointment;
import ir.ArkByte.hamyar.appointment.domain.AppointmentStatus;
import ir.ArkByte.hamyar.appointment.domain.ConsultationType;
import ir.ArkByte.hamyar.appointment.domain.VirtualSession;
import ir.ArkByte.hamyar.appointment.domain.VirtualSessionStatus;
import ir.ArkByte.hamyar.appointment.repository.VirtualSessionRepository;
import ir.ArkByte.hamyar.doctor.domain.AvailabilitySlot;
import ir.ArkByte.hamyar.doctor.domain.Doctor;
import ir.ArkByte.hamyar.doctor.domain.SlotSessionType;
import ir.ArkByte.hamyar.doctor.domain.Specialty;
import ir.ArkByte.hamyar.user.domain.Role;
import ir.ArkByte.hamyar.user.domain.RoleName;
import ir.ArkByte.hamyar.user.domain.User;
import jakarta.persistence.EntityManager;
import org.hibernate.annotations.DynamicUpdate;

/**
 * Persistence of the shared fallback link fields on {@link VirtualSession}.
 *
 * <p>Flyway is disabled on H2, so the schema comes from the JPA entities. The paired-null and
 * URL-shape database constraints of V45 are verified on PostgreSQL in
 * {@code VirtualSessionFallbackLinkPostgresIntegrationTest}.</p>
 */
@DataJpaTest
class VirtualSessionFallbackLinkPersistenceTest {

    private static final Instant START = Instant.parse("2035-06-01T10:00:00Z");
    private static final Instant END = START.plusSeconds(1800);
    private static final String MEET_URL = "https://meet.google.com/abc-defg-hij";

    @Autowired
    private EntityManager entityManager;

    @Autowired
    private VirtualSessionRepository sessions;

    private Appointment appointment;

    @BeforeEach
    void seed() {
        Role patientRole = new Role((short) 1, RoleName.PATIENT);
        Role doctorRole = new Role((short) 2, RoleName.DOCTOR);
        entityManager.persist(patientRole);
        entityManager.persist(doctorRole);

        User patient = user("fallback-patient@example.com", "0012345621", "بیمار تست", patientRole);
        User doctorUser = user("fallback-doctor@example.com", "0012345622", "دکتر تست", doctorRole);

        Specialty specialty = new Specialty("Fallback Test Specialty");
        entityManager.persist(specialty);
        Doctor doctor = new Doctor(doctorUser, specialty, "LIC-FALLBACK-1");
        entityManager.persist(doctor);

        AvailabilitySlot slot = new AvailabilitySlot(doctor, START, END, SlotSessionType.VIRTUAL);
        slot.setMeetingUrl("https://meet.jit.si/hamyar-fallback-test");
        entityManager.persist(slot);

        appointment = new Appointment(patient, doctor, slot, START, END, ConsultationType.VIRTUAL);
        appointment.setStatus(AppointmentStatus.CONFIRMED);
        entityManager.persist(appointment);
        entityManager.flush();
    }

    @Test
    @DisplayName("both fallback fields persist and reload with their values")
    void bothFallbackFieldsPersistAndReload() {
        Instant expiresAt = END.plusSeconds(600);
        VirtualSession session = new VirtualSession(appointment);
        session.setFallbackLinkUrl(MEET_URL);
        session.setFallbackLinkExpiresAt(expiresAt);
        entityManager.persist(session);
        entityManager.flush();
        entityManager.clear();

        VirtualSession reloaded = sessions.findById(session.getId()).orElseThrow();

        assertEquals(MEET_URL, reloaded.getFallbackLinkUrl());
        assertEquals(expiresAt, reloaded.getFallbackLinkExpiresAt());
        assertEquals(VirtualSessionStatus.SCHEDULED, reloaded.getStatus());
        assertEquals(appointment.getId(), reloaded.getAppointment().getId());
    }

    @Test
    @DisplayName("an existing session keeps both fallback fields NULL")
    void bothFieldsRemainNull() {
        VirtualSession session = new VirtualSession(appointment);
        entityManager.persist(session);
        entityManager.flush();
        entityManager.clear();

        VirtualSession reloaded = sessions.findById(session.getId()).orElseThrow();

        assertNull(reloaded.getFallbackLinkUrl());
        assertNull(reloaded.getFallbackLinkExpiresAt());
    }

    @Test
    @DisplayName("a 500 character fallback URL is stored without truncation")
    void maximumLengthUrlIsStored() {
        String url = "https://meet.google.com/" + "a".repeat(476);
        assertEquals(500, url.length());

        VirtualSession session = new VirtualSession(appointment);
        session.setFallbackLinkUrl(url);
        session.setFallbackLinkExpiresAt(END.plusSeconds(600));
        entityManager.persist(session);
        entityManager.flush();
        entityManager.clear();

        VirtualSession reloaded = sessions.findById(session.getId()).orElseThrow();

        assertEquals(url, reloaded.getFallbackLinkUrl());
    }

    @Test
    @DisplayName("VirtualSession uses @DynamicUpdate so updates touch only changed columns")
    void entityUsesDynamicUpdate() {
        assertNotNull(VirtualSession.class.getAnnotation(DynamicUpdate.class));
    }

    @Test
    @DisplayName("a stale lifecycle update does not overwrite the fallback columns")
    void staleLifecycleUpdateDoesNotOverwriteFallbackFields() {
        VirtualSession session = new VirtualSession(appointment);
        entityManager.persist(session);
        entityManager.flush();
        entityManager.clear();

        // Snapshot loaded before the fallback write, so it still holds NULL fallback fields.
        VirtualSession stale = sessions.findByAppointmentId(appointment.getId()).orElseThrow();

        Instant expiresAt = END.plusSeconds(600);
        entityManager.createNativeQuery("update virtual_sessions set fallback_link_url = ?, "
                        + "fallback_link_expires_at = ? where id = ?")
                .setParameter(1, MEET_URL)
                .setParameter(2, Timestamp.from(expiresAt))
                .setParameter(3, session.getId())
                .executeUpdate();

        stale.setStatus(VirtualSessionStatus.IN_PROGRESS);
        stale.setStartedAt(START);
        entityManager.flush();
        entityManager.clear();

        VirtualSession reloaded = sessions.findById(session.getId()).orElseThrow();
        assertEquals(VirtualSessionStatus.IN_PROGRESS, reloaded.getStatus());
        assertEquals(START, reloaded.getStartedAt());
        assertEquals(MEET_URL, reloaded.getFallbackLinkUrl());
        assertEquals(expiresAt, reloaded.getFallbackLinkExpiresAt());
    }

    @Test
    @DisplayName("a fallback update does not overwrite a concurrently changed lifecycle column")
    void fallbackUpdateDoesNotOverwriteLifecycleFields() {
        VirtualSession session = new VirtualSession(appointment);
        entityManager.persist(session);
        entityManager.flush();
        entityManager.clear();

        // Snapshot loaded while the session is still SCHEDULED.
        VirtualSession stale = sessions.findByAppointmentId(appointment.getId()).orElseThrow();

        entityManager.createNativeQuery("update virtual_sessions set status = 'IN_PROGRESS', "
                        + "started_at = ? where id = ?")
                .setParameter(1, Timestamp.from(START))
                .setParameter(2, session.getId())
                .executeUpdate();

        stale.setFallbackLinkUrl(MEET_URL);
        stale.setFallbackLinkExpiresAt(END.plusSeconds(600));
        entityManager.flush();
        entityManager.clear();

        VirtualSession reloaded = sessions.findById(session.getId()).orElseThrow();
        assertEquals(VirtualSessionStatus.IN_PROGRESS, reloaded.getStatus());
        assertEquals(START, reloaded.getStartedAt());
        assertEquals(MEET_URL, reloaded.getFallbackLinkUrl());
        assertEquals(END.plusSeconds(600), reloaded.getFallbackLinkExpiresAt());
    }

    @Test
    @DisplayName("existing session fields stay intact around the fallback columns")
    void existingSessionFieldsRemainIntact() {
        VirtualSession session = new VirtualSession(appointment);
        session.setStatus(VirtualSessionStatus.IN_PROGRESS);
        session.setStartedAt(START);
        entityManager.persist(session);
        entityManager.flush();

        session.setFallbackLinkUrl(MEET_URL);
        session.setFallbackLinkExpiresAt(END.plusSeconds(600));
        entityManager.flush();
        entityManager.clear();

        VirtualSession reloaded = sessions.findById(session.getId()).orElseThrow();

        assertEquals(VirtualSessionStatus.IN_PROGRESS, reloaded.getStatus());
        assertEquals(START, reloaded.getStartedAt());
        assertNull(reloaded.getEndedAt());
        assertNull(reloaded.getRecordingUrl());
        assertTrue(reloaded.getCreatedAt() != null && reloaded.getUpdatedAt() != null);
        assertEquals("https://meet.jit.si/hamyar-fallback-test",
                reloaded.getAppointment().getSlot().getMeetingUrl());
    }

    private User user(String email, String nationalId, String fullName, Role role) {
        User user = new User(email, "$2a$10$hash", fullName, nationalId, role);
        user.setPhone("0912" + nationalId.substring(4));
        user.setPasswordChangedAt(START);
        entityManager.persist(user);
        return user;
    }
}
