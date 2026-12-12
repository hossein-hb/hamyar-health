package ir.ArkByte.hamyar.video;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import ir.ArkByte.hamyar.appointment.domain.Appointment;
import ir.ArkByte.hamyar.appointment.domain.AppointmentStatus;
import ir.ArkByte.hamyar.appointment.domain.ConsultationType;
import ir.ArkByte.hamyar.appointment.domain.VirtualSession;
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
import ir.ArkByte.hamyar.video.service.JaasParticipantConnectionHandler;
import ir.ArkByte.hamyar.video.service.JaasParticipantConnectionService;
import ir.ArkByte.hamyar.video.service.JaasParticipantIdentityResolver;
import ir.ArkByte.hamyar.video.service.JaasRoomBindingHandler;
import ir.ArkByte.hamyar.video.service.JaasRoomBindingResolver;
import ir.ArkByte.hamyar.video.service.JaasWebhookClaimService;
import ir.ArkByte.hamyar.video.service.JaasWebhookEventProcessor;
import ir.ArkByte.hamyar.video.service.JaasWebhookEventWriter;
import ir.ArkByte.hamyar.video.service.JaasWebhookIntakeService;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;

/**
 * Room to session binding of a verified JaaS event (P2-03), against a real database.
 *
 * <p>Every cooperative bean opens its own transaction, so the class runs without a wrapping test
 * transaction: an uncommitted appointment is invisible to the mapping, and the status and the
 * binding must commit together for the assertions to see them.</p>
 */
@DataJpaTest
@EnableConfigurationProperties(JaasProperties.class)
@Import({JaasWebhookEventProcessor.class, JaasWebhookClaimService.class,
        JaasRoomBindingHandler.class, JaasRoomBindingResolver.class,
        JaasParticipantConnectionHandler.class, JaasParticipantConnectionService.class,
        JaasParticipantIdentityResolver.class, MeetingUrlGenerator.class,
        JaasWebhookIntakeService.class, JaasWebhookEventWriter.class,
        JaasRoomBindingHandlerTest.TestConfig.class})
@Transactional(propagation = Propagation.NOT_SUPPORTED)
class JaasRoomBindingHandlerTest {

    private static final Instant NOW = Instant.parse("2026-01-15T10:00:00Z");
    private static final String APP_ID = "vpaas-magic-cookie-1fc542a3e4414a44b2611668195e2bfe";
    private static final String OTHER_APP_ID = "vpaas-magic-cookie-0000000000000000000000000000ffff";
    private static final String ROOM = "hamyar-" + "4f4910c3a94b4f6e8d1f0b2c3d4e5f60";
    private static final String ROTATED_ROOM = "hamyar-" + "aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa";
    private static final String UNKNOWN_ROOM = "hamyar-" + "0123456789abcdef0123456789abcdef";
    private static final String MEETING_SESSION = "bcf942bf-e274-4a2b-bd7d-b34c44106add";
    private static final String PARTICIPANT_ID = "c97cc007";
    private static final String PARTICIPANT_JID = "c97cc007-f4ed-4102-b84e-d2a6ff42e6c7@8x8.vc";

    @Autowired private JaasWebhookEventRepository eventRepository;
    @Autowired private VirtualSessionRepository virtualSessionRepository;
    @Autowired private AppointmentRepository appointmentRepository;
    @Autowired private AvailabilitySlotRepository slotRepository;
    @Autowired private DoctorRepository doctorRepository;
    @Autowired private UserRepository userRepository;
    @Autowired private SpecialtyRepository specialtyRepository;
    @Autowired private RoleRepository roleRepository;
    @Autowired private JaasWebhookEventProcessor processor;
    @Autowired private JaasWebhookClaimService claimService;
    @Autowired private JaasWebhookIntakeService intakeService;
    @Autowired private JaasProperties properties;
    @Autowired private MeetingUrlGenerator meetingUrlGenerator;
    @Autowired private PlatformTransactionManager transactionManager;

    private TransactionTemplate transaction;
    private final Long[] newSessionId = new Long[1];
    private User patient;
    private Doctor doctor;
    private Long sessionId;
    private Long slotId;
    private Long appointmentId;

    @TestConfiguration(proxyBeanMethods = false)
    static class TestConfig {

        @Bean
        Clock webhookBindingClock() {
            return Clock.fixed(NOW, ZoneOffset.UTC);
        }

        /** Reads the stored body of a participant event; the application supplies the same type. */
        @Bean
        ObjectMapper webhookBindingObjectMapper() {
            return JsonMapper.builder().build();
        }
    }

    @BeforeEach
    void seedOneVirtualVisit() {
        transaction = new TransactionTemplate(transactionManager);
        properties.setAppId(APP_ID);

        transaction.executeWithoutResult(status -> {
            clearAll();
            Role patientRole = role((short) 1, RoleName.PATIENT);
            Role doctorRole = role((short) 2, RoleName.DOCTOR);
            patient = user("binding-patient@example.com", "0012345678", "بیمار تست", patientRole);
            User doctorUser = user("binding-doctor@example.com", "0098765432", "دکتر تست",
                    doctorRole);
            Specialty specialty = specialtyRepository.save(new Specialty("قلب و عروق"));
            doctor = doctorRepository.save(new Doctor(doctorUser, specialty, "LIC-BIND-1"));

            Visit visit = visit(ROOM, NOW.plusSeconds(3600));
            sessionId = visit.sessionId();
            slotId = visit.slotId();
            appointmentId = visit.appointmentId();
        });
    }

    @Test
    @DisplayName("an event that names the exact current room is bound to its virtual session")
    void exactRoomBindsTheSession() {
        JaasWebhookEvent event = storeEvent("key-exact", "ROOM_CREATED", APP_ID, ROOM, 1000L);

        process(event);

        JaasWebhookEvent stored = reloadEvent(event.getId());
        assertEquals(JaasWebhookEventStatus.PROCESSED, stored.getStatus());
        assertEquals(sessionId, stored.getVirtualSessionId());
        assertEquals(NOW, stored.getProcessedAt());
        assertNull(stored.getClaimToken());
        assertNull(stored.getErrorCode());
    }

    @Test
    @DisplayName("an event of another App ID is never bound, even with the same room name")
    void anotherAppIdDoesNotBind() {
        JaasWebhookEvent event = storeEvent("key-other-app", "ROOM_CREATED", OTHER_APP_ID, ROOM,
                1000L);

        process(event);

        JaasWebhookEvent stored = reloadEvent(event.getId());
        assertEquals(JaasWebhookEventStatus.IGNORED, stored.getStatus());
        assertNull(stored.getVirtualSessionId());
    }

    @Test
    @DisplayName("an unknown room stays unbound and touches no appointment")
    void unknownRoomDoesNotBind() {
        JaasWebhookEvent event = storeEvent("key-unknown-room", "ROOM_CREATED", APP_ID,
                UNKNOWN_ROOM, 1000L);

        process(event);

        JaasWebhookEvent stored = reloadEvent(event.getId());
        assertEquals(JaasWebhookEventStatus.IGNORED, stored.getStatus());
        assertNull(stored.getVirtualSessionId());
        assertEquals(AppointmentStatus.CONFIRMED, reloadAppointment().getStatus());
        assertEquals(meetingUrlGenerator.url(ROOM), reloadSlot().getMeetingUrl());
    }

    @Test
    @DisplayName("a room rotated by a cancellation no longer binds, the new room of the visit does")
    void rotatedRoomBindsNothingOfTheOldState() {
        rotateRoom(ROTATED_ROOM);

        JaasWebhookEvent oldEvent = storeParticipantEvent("key-old-room", "PARTICIPANT_JOINED",
                APP_ID, ROOM, 1000L);
        process(oldEvent);
        JaasWebhookEvent newEvent = storeParticipantEvent("key-new-room", "PARTICIPANT_JOINED",
                APP_ID, ROTATED_ROOM, 2000L);
        process(newEvent);

        assertEquals(JaasWebhookEventStatus.IGNORED, reloadEvent(oldEvent.getId()).getStatus());
        assertNull(reloadEvent(oldEvent.getId()).getVirtualSessionId());
        assertEquals(JaasWebhookEventStatus.PROCESSED, reloadEvent(newEvent.getId()).getStatus());
        assertEquals(sessionId, reloadEvent(newEvent.getId()).getVirtualSessionId());
    }

    @Test
    @DisplayName("the room of a cancelled appointment is not bound when it was not rotated")
    void cancelledAppointmentRoomDoesNotBind() {
        setAppointmentStatus(AppointmentStatus.CANCELLED);

        JaasWebhookEvent event = storeEvent("key-cancelled", "ROOM_CREATED", APP_ID, ROOM, 1000L);

        process(event);

        assertEquals(JaasWebhookEventStatus.IGNORED, reloadEvent(event.getId()).getStatus());
        assertNull(reloadEvent(event.getId()).getVirtualSessionId());
    }

    @Test
    @DisplayName("after a reschedule the old room binds nothing and the new room binds the new visit")
    void rescheduledVisitDoesNotReuseTheOldRoom() {
        transaction.executeWithoutResult(status -> {
            setStatusInside(appointmentId, AppointmentStatus.CANCELLED);
            rotateInside(slotId, ROTATED_ROOM);
            newSessionId[0] = visit("hamyar-" + "bbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbb",
                    NOW.plusSeconds(4 * 3600)).sessionId();
        });

        JaasWebhookEvent oldEvent = storeEvent("key-reschedule-old", "ROOM_DESTROYED", APP_ID, ROOM,
                1000L);
        process(oldEvent);
        JaasWebhookEvent newEvent = storeParticipantEvent("key-reschedule-new", "PARTICIPANT_JOINED",
                APP_ID, "hamyar-" + "bbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbb", 2000L);
        process(newEvent);

        assertEquals(JaasWebhookEventStatus.IGNORED, reloadEvent(oldEvent.getId()).getStatus());
        assertNull(reloadEvent(oldEvent.getId()).getVirtualSessionId());
        assertEquals(newSessionId[0], reloadEvent(newEvent.getId()).getVirtualSessionId());
    }

    @Test
    @DisplayName("a repeated delivery adds no row and keeps the single binding")
    void duplicateDeliveryKeepsOneBinding() {
        JaasWebhookEvent event = storeEvent("key-duplicate", "ROOM_CREATED", APP_ID, ROOM, 1000L);
        process(event);

        JaasWebhookEvent again = new JaasWebhookEvent("key-duplicate", "ROOM_CREATED", 1000L, "{}");
        again.setAppId(APP_ID);
        again.setFqn(APP_ID + "/" + ROOM);
        again.setRoomName(ROOM);

        assertFalse(intakeService.store(again), "the same idempotencyKey is a duplicate delivery");
        assertEquals(1, eventRepository.countByIdempotencyKey("key-duplicate"));
        assertEquals(sessionId, reloadEvent(event.getId()).getVirtualSessionId());
        assertEquals(1, reloadEvent(event.getId()).getAttempts());
    }

    @Test
    @DisplayName("ROOM_DESTROYED that arrives before ROOM_CREATED still binds the same session")
    void roomDestroyedBeforeRoomCreatedBinds() {
        JaasWebhookEvent destroyed = storeEvent("key-destroyed-first", "ROOM_DESTROYED", APP_ID,
                ROOM, 2000L);
        process(destroyed);
        JaasWebhookEvent created = storeEvent("key-created-second", "ROOM_CREATED", APP_ID, ROOM,
                1000L);
        process(created);

        assertEquals(JaasWebhookEventStatus.PROCESSED, reloadEvent(destroyed.getId()).getStatus());
        assertEquals(sessionId, reloadEvent(destroyed.getId()).getVirtualSessionId());
        assertEquals(sessionId, reloadEvent(created.getId()).getVirtualSessionId());
    }

    @Test
    @DisplayName("a participant event that arrives before ROOM_CREATED binds on its own room")
    void participantEventBeforeRoomCreatedBinds() {
        JaasWebhookEvent joined = storeParticipantEvent("key-joined-first", "PARTICIPANT_JOINED",
                APP_ID, ROOM, 1000L);

        process(joined);

        assertEquals(JaasWebhookEventStatus.PROCESSED, reloadEvent(joined.getId()).getStatus());
        assertEquals(sessionId, reloadEvent(joined.getId()).getVirtualSessionId());
    }

    @Test
    @DisplayName("an event with an earlier timestamp processed last binds to the same session")
    void outOfOrderTimestampsDoNotChangeTheBinding() {
        JaasWebhookEvent late = storeParticipantEvent("key-ts-late", "PARTICIPANT_LEFT", APP_ID,
                ROOM, 9000L);
        JaasWebhookEvent early = storeParticipantEvent("key-ts-early", "PARTICIPANT_JOINED", APP_ID,
                ROOM, 1000L);

        process(late);
        process(early);

        assertEquals(sessionId, reloadEvent(late.getId()).getVirtualSessionId());
        assertEquals(sessionId, reloadEvent(early.getId()).getVirtualSessionId());
    }

    @Test
    @DisplayName("two events of the same room processed at the same time bind the same session")
    void concurrentEventsOfOneRoomBindTheSameSession() throws Exception {
        JaasWebhookEvent joined = storeParticipantEvent("key-race-joined", "PARTICIPANT_JOINED",
                APP_ID, ROOM, 1000L);
        JaasWebhookEvent left = storeParticipantEvent("key-race-left", "PARTICIPANT_LEFT", APP_ID,
                ROOM, 2000L);

        CountDownLatch start = new CountDownLatch(1);
        ExecutorService executor = Executors.newFixedThreadPool(2);
        try {
            Callable<Void> first = () -> {
                start.await(5, TimeUnit.SECONDS);
                process(joined);
                return null;
            };
            Callable<Void> second = () -> {
                start.await(5, TimeUnit.SECONDS);
                process(left);
                return null;
            };
            List<Future<Void>> results = List.of(executor.submit(first), executor.submit(second));
            start.countDown();
            for (Future<Void> result : results) {
                result.get(20, TimeUnit.SECONDS);
            }
        } finally {
            executor.shutdownNow();
        }

        assertEquals(JaasWebhookEventStatus.PROCESSED, reloadEvent(joined.getId()).getStatus());
        assertEquals(JaasWebhookEventStatus.PROCESSED, reloadEvent(left.getId()).getStatus());
        assertEquals(sessionId, reloadEvent(joined.getId()).getVirtualSessionId());
        assertEquals(sessionId, reloadEvent(left.getId()).getVirtualSessionId());
    }

    @Test
    @DisplayName("a worker that lost the claim writes neither the status nor the binding")
    void bindingMovesWithTheStatusOfTheOwner() {
        JaasWebhookEvent event = storeEvent("key-fence-binding", "ROOM_CREATED", APP_ID, ROOM, 1000L);
        String token = claimService.claim(event.getId()).orElseThrow();

        processor.process(event.getId(), "claim-of-another-worker");

        JaasWebhookEvent untouched = reloadEvent(event.getId());
        assertEquals(JaasWebhookEventStatus.PROCESSING, untouched.getStatus());
        assertNull(untouched.getVirtualSessionId());
        assertNull(untouched.getProcessedAt());

        processor.process(event.getId(), token);

        JaasWebhookEvent stored = reloadEvent(event.getId());
        assertEquals(JaasWebhookEventStatus.PROCESSED, stored.getStatus());
        assertEquals(sessionId, stored.getVirtualSessionId());
        assertEquals(NOW, stored.getProcessedAt());
    }

    @Test
    @DisplayName("an ambiguous room with two owners is refused instead of picking one")
    void ambiguousRoomIsNotBound() {
        transaction.executeWithoutResult(status ->
                visit(ROOM, NOW.plusSeconds(8 * 3600)));

        JaasWebhookEvent event = storeEvent("key-ambiguous", "ROOM_CREATED", APP_ID, ROOM, 1000L);

        process(event);

        assertEquals(JaasWebhookEventStatus.IGNORED, reloadEvent(event.getId()).getStatus());
        assertNull(reloadEvent(event.getId()).getVirtualSessionId());
    }

    // ---------------------------------------------------------------------------------------------
    // helpers
    // ---------------------------------------------------------------------------------------------

    /** Inserts one virtual visit: slot, appointment and session, all in the caller's transaction. */
    private Visit visit(String room, Instant startAt) {
        AvailabilitySlot slot = new AvailabilitySlot(doctor, startAt, startAt.plusSeconds(1800),
                SlotSessionType.VIRTUAL);
        slot.setMeetingUrl(meetingUrlGenerator.url(room));
        slotRepository.save(slot);

        Appointment appointment = new Appointment(patient, doctor, slot, startAt,
                startAt.plusSeconds(1800), ConsultationType.VIRTUAL);
        appointment.setStatus(AppointmentStatus.CONFIRMED);
        appointmentRepository.save(appointment);

        VirtualSession session = virtualSessionRepository.save(new VirtualSession(appointment));
        return new Visit(session.getId(), slot.getId(), appointment.getId());
    }

    private void rotateRoom(String room) {
        transaction.executeWithoutResult(status -> rotateInside(slotId, room));
    }

    private void rotateInside(Long id, String room) {
        AvailabilitySlot slot = slotRepository.findById(id).orElseThrow();
        slot.setMeetingUrl(meetingUrlGenerator.url(room));
        slotRepository.saveAndFlush(slot);
    }

    private void setAppointmentStatus(AppointmentStatus status) {
        transaction.executeWithoutResult(state -> setStatusInside(appointmentId, status));
    }

    private void setStatusInside(Long id, AppointmentStatus status) {
        Appointment appointment = appointmentRepository.findById(id).orElseThrow();
        appointment.setStatus(status);
        appointmentRepository.saveAndFlush(appointment);
    }

    private void clearAll() {
        eventRepository.deleteAll();
        virtualSessionRepository.deleteAll();
        appointmentRepository.deleteAll();
        slotRepository.deleteAll();
        doctorRepository.deleteAll();
        userRepository.deleteAll();
    }

    private Role role(short id, RoleName name) {
        return roleRepository.findById(id).orElseGet(() -> roleRepository.save(new Role(id, name)));
    }

    private User user(String email, String nationalId, String fullName, Role role) {
        User user = new User(email, "$2a$10$hash", fullName, nationalId, role);
        user.setPhone("09120000000");
        user.setPasswordChangedAt(NOW);
        return userRepository.save(user);
    }

    private JaasWebhookEvent storeEvent(String key, String eventType, String appId, String room,
                                        long eventTs) {
        JaasWebhookEvent event = new JaasWebhookEvent(key, eventType, eventTs, "{}");
        event.setAppId(appId);
        event.setFqn(appId + "/" + room);
        event.setRoomName(room);
        return eventRepository.saveAndFlush(event);
    }

    /**
     * A participant event with the documented identifiers in its verified body; the connection is
     * stored by the participant handler, and only the binding is asserted in this class.
     */
    private JaasWebhookEvent storeParticipantEvent(String key, String eventType, String appId,
                                                   String room, long eventTs) {
        String body = "{\"eventType\":\"" + eventType + "\",\"sessionId\":\""
                + MEETING_SESSION + "\",\"data\":{\"participantId\":\"" + PARTICIPANT_ID
                + "\",\"participantJid\":\"" + PARTICIPANT_JID + "\"}}";
        JaasWebhookEvent event = new JaasWebhookEvent(key, eventType, eventTs, body);
        event.setAppId(appId);
        event.setFqn(appId + "/" + room);
        event.setRoomName(room);
        event.setSessionId(MEETING_SESSION);
        return eventRepository.saveAndFlush(event);
    }

    private void process(JaasWebhookEvent event) {
        String token = claimService.claim(event.getId()).orElseThrow();
        processor.process(event.getId(), token);
    }

    private JaasWebhookEvent reloadEvent(Long id) {
        return eventRepository.findById(id).orElseThrow();
    }

    private Appointment reloadAppointment() {
        return appointmentRepository.findById(appointmentId).orElseThrow();
    }

    private AvailabilitySlot reloadSlot() {
        return slotRepository.findById(slotId).orElseThrow();
    }

    /** Ids of one seeded visit, kept out of the managed entities once the transaction ended. */
    private record Visit(Long sessionId, Long slotId, Long appointmentId) {
    }
}
