package ir.ArkByte.hamyar.video;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Instant;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.context.annotation.Import;

import ir.ArkByte.hamyar.appointment.domain.Appointment;
import ir.ArkByte.hamyar.appointment.domain.AppointmentStatus;
import ir.ArkByte.hamyar.appointment.domain.ConsultationType;
import ir.ArkByte.hamyar.appointment.domain.VirtualSession;
import ir.ArkByte.hamyar.appointment.domain.VirtualSessionStatus;
import ir.ArkByte.hamyar.appointment.repository.AppointmentRepository;
import ir.ArkByte.hamyar.appointment.repository.VirtualSessionRepository;
import ir.ArkByte.hamyar.doctor.domain.AvailabilitySlot;
import ir.ArkByte.hamyar.doctor.domain.Doctor;
import ir.ArkByte.hamyar.doctor.domain.SlotSessionType;
import ir.ArkByte.hamyar.doctor.domain.Specialty;
import ir.ArkByte.hamyar.doctor.repository.AvailabilitySlotRepository;
import ir.ArkByte.hamyar.doctor.repository.DoctorRepository;
import ir.ArkByte.hamyar.doctor.repository.SpecialtyRepository;
import ir.ArkByte.hamyar.doctor.service.MeetingUrlGenerator;
import ir.ArkByte.hamyar.user.domain.Role;
import ir.ArkByte.hamyar.user.domain.RoleName;
import ir.ArkByte.hamyar.user.domain.User;
import ir.ArkByte.hamyar.user.repository.RoleRepository;
import ir.ArkByte.hamyar.user.repository.UserRepository;
import ir.ArkByte.hamyar.video.config.JaasProperties;
import ir.ArkByte.hamyar.video.domain.JaasWebhookEvent;
import ir.ArkByte.hamyar.video.domain.JaasWebhookEventStatus;
import ir.ArkByte.hamyar.video.repository.JaasWebhookEventRepository;
import ir.ArkByte.hamyar.video.service.JaasRoomBindingResolver;
import ir.ArkByte.hamyar.video.service.JaasWebhookProcessingState;
import ir.ArkByte.hamyar.video.service.JaasWebhookProcessingStateService;

/**
 * Webhook processing state of one virtual session (P2-09), against a real database.
 *
 * <p>The published room rule of P2-03 is imported unchanged; these tests cover which stored events
 * count for a visit: the ones already bound to it, and the queued ones of its exact current room.
 */
@DataJpaTest
@EnableConfigurationProperties(JaasProperties.class)
@Import({JaasWebhookProcessingStateService.class, JaasRoomBindingResolver.class,
        MeetingUrlGenerator.class})
class JaasWebhookProcessingStateServiceTest {

    private static final Instant START = Instant.parse("2026-12-11T10:00:00Z");
    private static final String APP_ID = "vpaas-magic-cookie-1fc542a3e4414a44b2611668195e2bfe";
    private static final String OTHER_APP_ID =
            "vpaas-magic-cookie-0000000000000000000000000000ffff";
    private static final String ROOM = "hamyar-4f4910c3a94b4f6e8d1f0b2c3d4e5f60";
    private static final String OTHER_ROOM = "hamyar-aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa";

    @Autowired private JaasWebhookProcessingStateService service;
    @Autowired private JaasWebhookEventRepository eventRepository;
    @Autowired private VirtualSessionRepository virtualSessionRepository;
    @Autowired private AppointmentRepository appointmentRepository;
    @Autowired private AvailabilitySlotRepository slotRepository;
    @Autowired private DoctorRepository doctorRepository;
    @Autowired private UserRepository userRepository;
    @Autowired private SpecialtyRepository specialtyRepository;
    @Autowired private RoleRepository roleRepository;
    @Autowired private JaasProperties properties;
    @Autowired private MeetingUrlGenerator meetingUrlGenerator;

    private Doctor doctor;
    private User patient;
    private VirtualSession session;
    private int eventCounter;

    @BeforeEach
    void seedOneVisitWithAManagedRoom() {
        eventCounter = 0;
        properties.setAppId(APP_ID);

        Role patientRole = role((short) 1, RoleName.PATIENT);
        Role doctorRole = role((short) 2, RoleName.DOCTOR);
        patient = user("state-patient@example.com", "0012345678", "بیمار تست", patientRole);
        User doctorUser = user("state-doctor@example.com", "0098765432", "دکتر تست", doctorRole);
        Specialty specialty = specialtyRepository.save(new Specialty("قلب و عروق"));
        doctor = doctorRepository.save(new Doctor(doctorUser, specialty, "LIC-STATE-1"));

        session = visit(ROOM, START);
    }

    @Test
    @DisplayName("a visit without events is settled with every count at zero")
    void noEventsIsSettled() {
        JaasWebhookProcessingState state = state();

        assertTrue(state.isSettled());
        assertEquals(0, state.pendingCount() + state.processingCount() + state.retryWaitingCount()
                + state.failedCount() + state.processedCount() + state.ignoredCount());
    }

    @Test
    @DisplayName("a visit without a session row has no events")
    void noSessionHasNoEvents() {
        JaasWebhookProcessingState state = service.stateOf(null, null);

        assertTrue(state.isSettled());
        assertEquals(0, state.processedCount());
    }

    @Test
    @DisplayName("each real status is counted, and a retry is not a first wait")
    void everyStatusIsCounted() {
        unbound(JaasWebhookEventStatus.PENDING, 0, APP_ID, ROOM, ROOM);
        unbound(JaasWebhookEventStatus.PENDING, 3, APP_ID, ROOM, ROOM);
        unbound(JaasWebhookEventStatus.PROCESSING, 1, APP_ID, ROOM, ROOM);
        unbound(JaasWebhookEventStatus.PROCESSED, 1, APP_ID, ROOM, ROOM);
        unbound(JaasWebhookEventStatus.FAILED, 5, APP_ID, ROOM, ROOM);
        unbound(JaasWebhookEventStatus.IGNORED, 1, APP_ID, ROOM, ROOM);

        JaasWebhookProcessingState state = state();

        assertEquals(1, state.pendingCount());
        assertEquals(1, state.retryWaitingCount());
        assertEquals(1, state.processingCount());
        assertEquals(1, state.processedCount());
        assertEquals(1, state.failedCount());
        assertEquals(1, state.ignoredCount());
        assertFalse(state.isSettled());
    }

    @Test
    @DisplayName("processed and ignored events alone are settled")
    void finalEventsAreSettled() {
        unbound(JaasWebhookEventStatus.PROCESSED, 1, APP_ID, ROOM, ROOM);
        unbound(JaasWebhookEventStatus.IGNORED, 1, APP_ID, ROOM, ROOM);

        JaasWebhookProcessingState state = state();

        assertTrue(state.isSettled());
        assertEquals(2, state.processedCount() + state.ignoredCount());
    }

    @Test
    @DisplayName("a queued event of another room is not counted")
    void otherRoomIsNotCounted() {
        unbound(JaasWebhookEventStatus.PENDING, 0, APP_ID, OTHER_ROOM, OTHER_ROOM);

        JaasWebhookProcessingState state = state();

        assertTrue(state.isSettled());
        assertEquals(0, state.pendingCount());
    }

    @Test
    @DisplayName("a queued event of the same room under another App ID is not counted")
    void otherAppIdIsNotCounted() {
        unbound(JaasWebhookEventStatus.PENDING, 0, OTHER_APP_ID, ROOM, ROOM);

        JaasWebhookProcessingState state = state();

        assertTrue(state.isSettled());
        assertEquals(0, state.pendingCount());
    }

    @Test
    @DisplayName("a queued event whose fqn does not match its App ID and room is not counted")
    void inconsistentFqnIsNotCounted() {
        unbound(JaasWebhookEventStatus.PENDING, 0, APP_ID, ROOM, OTHER_ROOM);

        JaasWebhookProcessingState state = state();

        assertTrue(state.isSettled());
        assertEquals(0, state.pendingCount());
    }

    @Test
    @DisplayName("an already bound event counts even when its room changed later")
    void boundEventCounts() {
        JaasWebhookEvent bound = finalEvent(JaasWebhookEventStatus.PROCESSED, APP_ID, OTHER_ROOM);
        bound.setVirtualSessionId(session.getId());
        eventRepository.saveAndFlush(bound);

        JaasWebhookProcessingState state = state();

        assertEquals(1, state.processedCount());
        assertTrue(state.isSettled());
    }

    @Test
    @DisplayName("a queued event of an ambiguous room belongs to no visit")
    void ambiguousRoomIsNotCounted() {
        visit(ROOM, START.plusSeconds(3600));
        unbound(JaasWebhookEventStatus.PENDING, 0, APP_ID, ROOM, ROOM);

        JaasWebhookProcessingState state = state();

        assertTrue(state.isSettled());
        assertEquals(0, state.pendingCount());
    }

    @Test
    @DisplayName("without a configured App ID a queued event is never attributed, a bound one is")
    void withoutAppIdOnlyBoundEventsCount() {
        properties.setAppId("");
        unbound(JaasWebhookEventStatus.PENDING, 0, APP_ID, ROOM, ROOM);
        JaasWebhookEvent bound = finalEvent(JaasWebhookEventStatus.PROCESSED, APP_ID, ROOM);
        bound.setVirtualSessionId(session.getId());
        eventRepository.saveAndFlush(bound);

        JaasWebhookProcessingState state = state();

        assertEquals(0, state.pendingCount());
        assertEquals(1, state.processedCount());
    }

    @Test
    @DisplayName("a cancelled visit owns no room, so its queue is not attributed")
    void cancelledVisitOwnsNoRoom() {
        session.setStatus(VirtualSessionStatus.CANCELLED);
        virtualSessionRepository.saveAndFlush(session);
        unbound(JaasWebhookEventStatus.PENDING, 0, APP_ID, ROOM, ROOM);

        JaasWebhookProcessingState state = state();

        assertTrue(state.isSettled());
        assertEquals(0, state.pendingCount());
    }

    // ---------------------------------------------------------------------------------------------
    // helpers
    // ---------------------------------------------------------------------------------------------

    private JaasWebhookProcessingState state() {
        return service.stateOf(session.getId(), meetingUrlGenerator.url(ROOM));
    }

    private VirtualSession visit(String room, Instant startAt) {
        AvailabilitySlot slot = new AvailabilitySlot(doctor, startAt, startAt.plusSeconds(1800),
                SlotSessionType.VIRTUAL);
        slot.setMeetingUrl(meetingUrlGenerator.url(room));
        slotRepository.save(slot);

        Appointment appointment = new Appointment(patient, doctor, slot, startAt,
                startAt.plusSeconds(1800), ConsultationType.VIRTUAL);
        appointment.setStatus(AppointmentStatus.CONFIRMED);
        appointmentRepository.save(appointment);

        return virtualSessionRepository.save(new VirtualSession(appointment));
    }

    /** A row without a binding, as intake stores it: the database forbids one before the attempt. */
    private JaasWebhookEvent unbound(JaasWebhookEventStatus status, int attempts, String appId,
                                     String room, String fqnRoom) {
        return stored(status, attempts, appId, room, appId + "/" + fqnRoom);
    }

    private JaasWebhookEvent finalEvent(JaasWebhookEventStatus status, String appId, String room) {
        return stored(status, 1, appId, room, appId + "/" + room);
    }

    private JaasWebhookEvent stored(JaasWebhookEventStatus status, int attempts, String appId,
                                    String room, String fqn) {
        eventCounter++;
        JaasWebhookEvent event = new JaasWebhookEvent("key-state-" + eventCounter,
                "PARTICIPANT_JOINED", 1000L + eventCounter, "{}");
        event.setAppId(appId);
        event.setRoomName(room);
        event.setFqn(fqn);
        event.setStatus(status);
        event.setAttempts(attempts);
        if (status != JaasWebhookEventStatus.PENDING
                && status != JaasWebhookEventStatus.PROCESSING) {
            event.setProcessedAt(START);
        }
        return eventRepository.saveAndFlush(event);
    }

    private Role role(short id, RoleName name) {
        return roleRepository.findById(id).orElseGet(() -> roleRepository.save(new Role(id, name)));
    }

    private User user(String email, String nationalId, String fullName, Role role) {
        User user = new User(email, "$2a$10$hash", fullName, nationalId, role);
        user.setPhone("09120000000");
        user.setPasswordChangedAt(START);
        return userRepository.save(user);
    }
}
