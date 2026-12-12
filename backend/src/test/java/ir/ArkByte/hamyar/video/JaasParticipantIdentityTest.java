package ir.ArkByte.hamyar.video;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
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
import ir.ArkByte.hamyar.video.domain.JaasParticipantConnection;
import ir.ArkByte.hamyar.video.domain.JaasWebhookEvent;
import ir.ArkByte.hamyar.video.domain.JaasWebhookEventStatus;
import ir.ArkByte.hamyar.video.repository.JaasParticipantConnectionRepository;
import ir.ArkByte.hamyar.video.repository.JaasWebhookEventRepository;
import ir.ArkByte.hamyar.video.service.JaasParticipantConnectionHandler;
import ir.ArkByte.hamyar.video.service.JaasParticipantConnectionService;
import ir.ArkByte.hamyar.video.service.JaasParticipantIdentityResolver;
import ir.ArkByte.hamyar.video.service.JaasRoomBindingHandler;
import ir.ArkByte.hamyar.video.service.JaasRoomBindingResolver;
import ir.ArkByte.hamyar.video.service.JaasWebhookClaimService;
import ir.ArkByte.hamyar.video.service.JaasWebhookEventProcessor;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;

/**
 * Verified participant identity of the JaaS inbox (P2-06), against a real database.
 *
 * <p>The class runs without a wrapping test transaction, because the processor opens its own: the
 * connection row, its identity and the {@code PROCESSED} status must commit together.</p>
 */
@DataJpaTest
@EnableConfigurationProperties(JaasProperties.class)
@Import({JaasWebhookEventProcessor.class, JaasWebhookClaimService.class,
        JaasRoomBindingHandler.class, JaasRoomBindingResolver.class,
        JaasParticipantConnectionHandler.class, JaasParticipantConnectionService.class,
        JaasParticipantIdentityResolver.class, MeetingUrlGenerator.class,
        JaasParticipantIdentityTest.TestConfig.class})
@Transactional(propagation = Propagation.NOT_SUPPORTED)
class JaasParticipantIdentityTest {

    private static final Instant NOW = Instant.parse("2026-01-15T10:00:00Z");
    private static final String APP_ID = "vpaas-magic-cookie-1fc542a3e4414a44b2611668195e2bfe";
    private static final String ROOM = "hamyar-4f4910c3a94b4f6e8d1f0b2c3d4e5f60";
    private static final String OTHER_ROOM = "hamyar-0123456789abcdef0123456789abcdef";
    private static final String MEETING_SESSION = "bcf942bf-e274-4a2b-bd7d-b34c44106add";
    private static final String OTHER_MEETING_SESSION = "9a441d60-ceaf-4eba-b0a8-a7d940a76e1b";
    private static final String PARTICIPANT_ID = "c97cc007";
    private static final String PARTICIPANT_JID = "c97cc007-f4ed-4102-b84e-d2a6ff42e6c7@8x8.vc";
    private static final String OTHER_JID = "fc1ea14a-9bca-4218-a563-8c627e803d56@8x8.vc";

    @Autowired private JaasWebhookEventRepository eventRepository;
    @Autowired private JaasParticipantConnectionRepository connectionRepository;
    @Autowired private VirtualSessionRepository virtualSessionRepository;
    @Autowired private AppointmentRepository appointmentRepository;
    @Autowired private AvailabilitySlotRepository slotRepository;
    @Autowired private DoctorRepository doctorRepository;
    @Autowired private UserRepository userRepository;
    @Autowired private SpecialtyRepository specialtyRepository;
    @Autowired private RoleRepository roleRepository;
    @Autowired private JaasWebhookEventProcessor processor;
    @Autowired private JaasWebhookClaimService claimService;
    @Autowired private JaasProperties properties;
    @Autowired private MeetingUrlGenerator meetingUrlGenerator;
    @Autowired private PlatformTransactionManager transactionManager;

    private TransactionTemplate transaction;
    private User patient;
    private User doctorUser;
    private User otherPatient;
    private Appointment appointment;
    private AvailabilitySlot slot;
    private Long sessionId;

    @TestConfiguration(proxyBeanMethods = false)
    static class TestConfig {

        @Bean
        Clock participantIdentityClock() {
            return Clock.fixed(NOW, ZoneOffset.UTC);
        }

        @Bean
        ObjectMapper participantIdentityObjectMapper() {
            return JsonMapper.builder().build();
        }
    }

    @BeforeEach
    void seedTwoVirtualVisits() {
        transaction = new TransactionTemplate(transactionManager);
        properties.setAppId(APP_ID);

        transaction.executeWithoutResult(status -> {
            clearAll();
            Role patientRole = role((short) 1, RoleName.PATIENT);
            Role doctorRole = role((short) 2, RoleName.DOCTOR);
            patient = user("identity-patient@example.com", "0012345678", "بیمار تست", patientRole);
            doctorUser = user("identity-doctor@example.com", "0098765432", "دکتر تست", doctorRole);
            otherPatient = user("identity-other@example.com", "0055555555", "بیمار دیگر",
                    patientRole);
            Specialty specialty = specialtyRepository.save(new Specialty("قلب و عروق"));
            Doctor doctor = doctorRepository.save(new Doctor(doctorUser, specialty, "LIC-ID-1"));

            Instant startAt = NOW.plusSeconds(3600);
            slot = new AvailabilitySlot(doctor, startAt, startAt.plusSeconds(1800),
                    SlotSessionType.VIRTUAL);
            slot.setMeetingUrl(meetingUrlGenerator.url(ROOM));
            slotRepository.save(slot);

            appointment = new Appointment(patient, doctor, slot, startAt, startAt.plusSeconds(1800),
                    ConsultationType.VIRTUAL);
            appointment.setStatus(AppointmentStatus.CONFIRMED);
            appointmentRepository.save(appointment);
            sessionId = virtualSessionRepository.save(new VirtualSession(appointment)).getId();

            // A second visit of the same doctor, in another room, with another patient.
            AvailabilitySlot otherSlot = new AvailabilitySlot(doctor, startAt.plusSeconds(7200),
                    startAt.plusSeconds(9000), SlotSessionType.VIRTUAL);
            otherSlot.setMeetingUrl(meetingUrlGenerator.url(OTHER_ROOM));
            slotRepository.save(otherSlot);
            Appointment otherAppointment = new Appointment(otherPatient, doctor, otherSlot,
                    startAt.plusSeconds(7200), startAt.plusSeconds(9000), ConsultationType.VIRTUAL);
            otherAppointment.setStatus(AppointmentStatus.CONFIRMED);
            appointmentRepository.save(otherAppointment);
            virtualSessionRepository.save(new VirtualSession(otherAppointment));
        });
    }

    // ---------------------------------------------------------------------------------------------
    // successful resolution
    // ---------------------------------------------------------------------------------------------

    @Test
    @DisplayName("a doctor JOINED event resolves to the doctor of the appointment")
    void doctorJoinResolvesToTheDoctor() {
        JaasWebhookEvent join = storeEvent("key-doctor-join", "PARTICIPANT_JOINED", ROOM,
                MEETING_SESSION, PARTICIPANT_ID, PARTICIPANT_JID, doctorId(), null, 1000L);

        process(join);

        assertEquals(JaasWebhookEventStatus.PROCESSED, reloadEvent(join.getId()).getStatus());
        JaasParticipantConnection connection = onlyConnection();
        assertEquals(doctorUser.getId(), connection.getParticipantUserId());
        assertEquals(RoleName.DOCTOR, connection.getParticipantRole());
        assertEquals(sessionId, connection.getVirtualSessionId());
        assertEquals(PARTICIPANT_JID, connection.getParticipantJid());
    }

    @Test
    @DisplayName("a patient JOINED event resolves to the patient of the appointment")
    void patientJoinResolvesToThePatient() {
        process(storeEvent("key-patient-join", "PARTICIPANT_JOINED", ROOM, MEETING_SESSION,
                PARTICIPANT_ID, PARTICIPANT_JID, patientId(), null, 1000L));

        JaasParticipantConnection connection = onlyConnection();
        assertEquals(patient.getId(), connection.getParticipantUserId());
        assertEquals(RoleName.PATIENT, connection.getParticipantRole());
    }

    @Test
    @DisplayName("the two parties of one visit get different roles and different ids")
    void theTwoPartiesGetDifferentRoles() {
        process(storeEvent("key-both-doctor", "PARTICIPANT_JOINED", ROOM, MEETING_SESSION,
                PARTICIPANT_ID, PARTICIPANT_JID, doctorId(), null, 1000L));
        process(storeEvent("key-both-patient", "PARTICIPANT_JOINED", ROOM, MEETING_SESSION,
                "fc1ea14a", OTHER_JID, patientId(), null, 1100L));

        List<JaasParticipantConnection> connections = connections();
        assertEquals(2, connections.size());
        JaasParticipantConnection doctor = connectionOf(PARTICIPANT_JID);
        JaasParticipantConnection patientConnection = connectionOf(OTHER_JID);
        assertEquals(RoleName.DOCTOR, doctor.getParticipantRole());
        assertEquals(RoleName.PATIENT, patientConnection.getParticipantRole());
        assertNotEquals(doctor.getParticipantUserId(), patientConnection.getParticipantUserId());
    }

    @Test
    @DisplayName("two connections of one verified user stay two rows with the same identity")
    void twoConnectionsOfOneUserStaySeparate() {
        process(storeEvent("key-two-1", "PARTICIPANT_JOINED", ROOM, MEETING_SESSION,
                PARTICIPANT_ID, PARTICIPANT_JID, doctorId(), null, 1000L));
        process(storeEvent("key-two-2", "PARTICIPANT_JOINED", ROOM, MEETING_SESSION,
                "fc1ea14a", OTHER_JID, doctorId(), null, 1100L));

        List<JaasParticipantConnection> connections = connections();
        assertEquals(2, connections.size(), "one person with two connections keeps two rows");
        for (JaasParticipantConnection connection : connections) {
            assertEquals(doctorUser.getId(), connection.getParticipantUserId());
            assertEquals(RoleName.DOCTOR, connection.getParticipantRole());
        }
    }

    @Test
    @DisplayName("a reconnect in a new meeting session keeps the same verified identity")
    void reconnectInANewMeetingSessionKeepsTheIdentity() {
        process(storeEvent("key-reconnect-1", "PARTICIPANT_JOINED", ROOM, MEETING_SESSION,
                PARTICIPANT_ID, PARTICIPANT_JID, patientId(), null, 1000L));
        process(storeEvent("key-reconnect-2", "PARTICIPANT_JOINED", ROOM, OTHER_MEETING_SESSION,
                PARTICIPANT_ID, PARTICIPANT_JID, patientId(), null, 5000L));

        List<JaasParticipantConnection> connections = connections();
        assertEquals(2, connections.size());
        for (JaasParticipantConnection connection : connections) {
            assertEquals(patient.getId(), connection.getParticipantUserId());
            assertEquals(RoleName.PATIENT, connection.getParticipantRole());
        }
    }

    // ---------------------------------------------------------------------------------------------
    // security
    // ---------------------------------------------------------------------------------------------

    @Test
    @DisplayName("a user id that is no party of the appointment stays unresolved")
    void anUnknownUserIdStaysUnresolved() {
        JaasWebhookEvent join = storeEvent("key-stranger", "PARTICIPANT_JOINED", ROOM,
                MEETING_SESSION, PARTICIPANT_ID, PARTICIPANT_JID, "999999", null, 1000L);

        process(join);

        assertEquals(JaasWebhookEventStatus.PROCESSED, reloadEvent(join.getId()).getStatus());
        JaasParticipantConnection connection = onlyConnection();
        assertNull(connection.getParticipantUserId());
        assertNull(connection.getParticipantRole());
        assertEquals(Instant.ofEpochMilli(1000L), connection.getJoinedAt(),
                "the timing of the connection is still valid");
    }

    @Test
    @DisplayName("a stranger cannot become the doctor")
    void aStrangerCannotBecomeTheDoctor() {
        process(storeEvent("key-fake-doctor", "PARTICIPANT_JOINED", ROOM, MEETING_SESSION,
                PARTICIPANT_ID, PARTICIPANT_JID, "1", null, 1000L));

        JaasParticipantConnection connection = onlyConnection();
        assertNotEquals(RoleName.DOCTOR, connection.getParticipantRole());
        assertNull(connection.getParticipantUserId());
    }

    @Test
    @DisplayName("a stranger cannot become the patient")
    void aStrangerCannotBecomeThePatient() {
        process(storeEvent("key-fake-patient", "PARTICIPANT_JOINED", ROOM, MEETING_SESSION,
                PARTICIPANT_ID, PARTICIPANT_JID, "2", null, 1000L));

        JaasParticipantConnection connection = onlyConnection();
        assertNotEquals(RoleName.PATIENT, connection.getParticipantRole());
        assertNull(connection.getParticipantUserId());
    }

    @Test
    @DisplayName("the patient id never resolves as the doctor")
    void thePatientNeverResolvesAsTheDoctor() {
        process(storeEvent("key-patient-not-doctor", "PARTICIPANT_JOINED", ROOM, MEETING_SESSION,
                PARTICIPANT_ID, PARTICIPANT_JID, patientId(), null, 1000L));

        JaasParticipantConnection connection = onlyConnection();
        assertNotEquals(RoleName.DOCTOR, connection.getParticipantRole());
        assertEquals(RoleName.PATIENT, connection.getParticipantRole());
    }

    @Test
    @DisplayName("the doctor id never resolves as the patient")
    void theDoctorNeverResolvesAsThePatient() {
        process(storeEvent("key-doctor-not-patient", "PARTICIPANT_JOINED", ROOM, MEETING_SESSION,
                PARTICIPANT_ID, PARTICIPANT_JID, doctorId(), null, 1000L));

        JaasParticipantConnection connection = onlyConnection();
        assertNotEquals(RoleName.PATIENT, connection.getParticipantRole());
        assertEquals(RoleName.DOCTOR, connection.getParticipantRole());
    }

    @Test
    @DisplayName("a participant of another appointment is not associated with this visit")
    void aParticipantOfAnotherAppointmentIsNotAssociated() {
        process(storeEvent("key-other-visit", "PARTICIPANT_JOINED", ROOM, MEETING_SESSION,
                PARTICIPANT_ID, PARTICIPANT_JID, String.valueOf(otherPatient.getId()), null, 1000L));

        JaasParticipantConnection connection = onlyConnection();
        assertNull(connection.getParticipantUserId());
        assertNull(connection.getParticipantRole());
        assertEquals(sessionId, connection.getVirtualSessionId());
    }

    @Test
    @DisplayName("an event of a rotated room binds nothing and resolves no identity")
    void anEventOfARotatedRoomIsNotAssociated() {
        transaction.executeWithoutResult(status -> {
            AvailabilitySlot stored = slotRepository.findById(slot.getId()).orElseThrow();
            stored.setMeetingUrl(meetingUrlGenerator.url(OTHER_ROOM));
            slotRepository.save(stored);
        });

        JaasWebhookEvent event = storeEvent("key-rotated", "PARTICIPANT_JOINED", ROOM,
                MEETING_SESSION, PARTICIPANT_ID, PARTICIPANT_JID, doctorId(), null, 1000L);

        process(event);

        assertEquals(JaasWebhookEventStatus.IGNORED, reloadEvent(event.getId()).getStatus());
        assertNull(reloadEvent(event.getId()).getVirtualSessionId());
        assertEquals(0, connections().size());
    }

    @Test
    @DisplayName("an event without a usable user id keeps the connection and stays unresolved")
    void anEventWithoutAUserIdStaysUnresolved() {
        process(storeEvent("key-no-id", "PARTICIPANT_JOINED", ROOM, MEETING_SESSION,
                PARTICIPANT_ID, PARTICIPANT_JID, null, null, 1000L));
        process(storeEvent("key-bad-id", "PARTICIPANT_JOINED", ROOM, MEETING_SESSION,
                "fc1ea14a", OTHER_JID, "auth0|user-1", null, 1100L));

        List<JaasParticipantConnection> connections = connections();
        assertEquals(2, connections.size());
        for (JaasParticipantConnection connection : connections) {
            assertNull(connection.getParticipantUserId());
            assertNull(connection.getParticipantRole());
        }
    }

    // ---------------------------------------------------------------------------------------------
    // lifecycle and consistency
    // ---------------------------------------------------------------------------------------------

    @Test
    @DisplayName("a duplicate JOINED keeps one row and one identity")
    void aDuplicateJoinKeepsOneIdentity() {
        process(storeEvent("key-dup-1", "PARTICIPANT_JOINED", ROOM, MEETING_SESSION,
                PARTICIPANT_ID, PARTICIPANT_JID, doctorId(), null, 1000L));
        process(storeEvent("key-dup-2", "PARTICIPANT_JOINED", ROOM, MEETING_SESSION,
                PARTICIPANT_ID, PARTICIPANT_JID, doctorId(), null, 1000L));

        assertEquals(1, connections().size());
        assertEquals(doctorUser.getId(), onlyConnection().getParticipantUserId());
        assertEquals(RoleName.DOCTOR, onlyConnection().getParticipantRole());
    }

    @Test
    @DisplayName("a LEAVE that arrives before its JOIN resolves the identity of the one row")
    void aLeaveBeforeItsJoinStillResolvesTheIdentity() {
        process(storeEvent("key-early-leave", "PARTICIPANT_LEFT", ROOM, MEETING_SESSION,
                PARTICIPANT_ID, PARTICIPANT_JID, doctorId(), "left", 2000L));

        JaasParticipantConnection afterLeave = onlyConnection();
        assertNull(afterLeave.getJoinedAt());
        assertEquals(doctorUser.getId(), afterLeave.getParticipantUserId());

        process(storeEvent("key-late-join", "PARTICIPANT_JOINED", ROOM, MEETING_SESSION,
                PARTICIPANT_ID, PARTICIPANT_JID, doctorId(), null, 1000L));

        JaasParticipantConnection afterJoin = onlyConnection();
        assertEquals(Instant.ofEpochMilli(1000L), afterJoin.getJoinedAt());
        assertEquals(Instant.ofEpochMilli(2000L), afterJoin.getLeftAt());
        assertEquals(doctorUser.getId(), afterJoin.getParticipantUserId());
        assertEquals(RoleName.DOCTOR, afterJoin.getParticipantRole());
    }

    @Test
    @DisplayName("a reused JaaS identifier does not move the row to the other party")
    void aReusedIdentifierDoesNotChangeTheIdentity() {
        process(storeEvent("key-reuse-join", "PARTICIPANT_JOINED", ROOM, MEETING_SESSION,
                PARTICIPANT_ID, PARTICIPANT_JID, doctorId(), null, 1000L));
        process(storeEvent("key-reuse-leave", "PARTICIPANT_LEFT", ROOM, MEETING_SESSION,
                PARTICIPANT_ID, PARTICIPANT_JID, patientId(), "left", 2000L));

        JaasParticipantConnection connection = onlyConnection();
        assertEquals(doctorUser.getId(), connection.getParticipantUserId(),
                "the first verified identity is never replaced");
        assertEquals(RoleName.DOCTOR, connection.getParticipantRole());
        assertEquals(Instant.ofEpochMilli(2000L), connection.getLeftAt());
    }

    @Test
    @DisplayName("a cancelled appointment keeps its history and binds nothing new")
    void aCancelledAppointmentKeepsItsHistory() {
        process(storeEvent("key-before-cancel", "PARTICIPANT_JOINED", ROOM, MEETING_SESSION,
                PARTICIPANT_ID, PARTICIPANT_JID, doctorId(), null, 1000L));

        transaction.executeWithoutResult(status -> {
            Appointment stored = appointmentRepository.findById(appointment.getId()).orElseThrow();
            stored.setStatus(AppointmentStatus.CANCELLED);
            appointmentRepository.save(stored);
            AvailabilitySlot storedSlot = slotRepository.findById(slot.getId()).orElseThrow();
            storedSlot.setMeetingUrl(meetingUrlGenerator.url(OTHER_ROOM));
            slotRepository.save(storedSlot);
        });

        JaasWebhookEvent late = storeEvent("key-after-cancel", "PARTICIPANT_JOINED", ROOM,
                MEETING_SESSION, "fc1ea14a", OTHER_JID, patientId(), null, 3000L);
        process(late);

        assertEquals(JaasWebhookEventStatus.IGNORED, reloadEvent(late.getId()).getStatus());
        assertEquals(1, connections().size());
        assertEquals(doctorUser.getId(), onlyConnection().getParticipantUserId(),
                "the historical row keeps its verified identity");
    }

    @Test
    @DisplayName("a historical connection row stays unresolved and is not rewritten")
    void aHistoricalRowStaysUnresolved() {
        Long historicalId = transaction.execute(status -> {
            JaasParticipantConnection historical = new JaasParticipantConnection(sessionId,
                    MEETING_SESSION, "aaaaaaaa", "aaaaaaaa-0000-0000-0000-000000000000@8x8.vc");
            historical.setJoinedAt(Instant.ofEpochMilli(500L));
            historical.setLeftAt(Instant.ofEpochMilli(900L));
            return connectionRepository.saveAndFlush(historical).getId();
        });

        process(storeEvent("key-new-row", "PARTICIPANT_JOINED", ROOM, MEETING_SESSION,
                PARTICIPANT_ID, PARTICIPANT_JID, doctorId(), null, 1000L));

        JaasParticipantConnection historical = connectionRepository.findById(historicalId)
                .orElseThrow();
        assertNull(historical.getParticipantUserId());
        assertNull(historical.getParticipantRole());
        assertEquals(Instant.ofEpochMilli(500L), historical.getJoinedAt());
        assertEquals(2, connections().size());
    }

    @Test
    @DisplayName("concurrent verified and unverified events keep the verified identity")
    void concurrentEventsKeepTheVerifiedIdentity() throws Exception {
        JaasWebhookEvent verified = storeEvent("key-race-verified", "PARTICIPANT_JOINED", ROOM,
                MEETING_SESSION, PARTICIPANT_ID, PARTICIPANT_JID, doctorId(), null, 1000L);
        JaasWebhookEvent unverified = storeEvent("key-race-unverified", "PARTICIPANT_JOINED", ROOM,
                MEETING_SESSION, PARTICIPANT_ID, PARTICIPANT_JID, null, null, 1200L);

        CountDownLatch start = new CountDownLatch(1);
        ExecutorService executor = Executors.newFixedThreadPool(2);
        try {
            Callable<Void> first = () -> {
                start.await(5, TimeUnit.SECONDS);
                process(verified);
                return null;
            };
            Callable<Void> second = () -> {
                start.await(5, TimeUnit.SECONDS);
                process(unverified);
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

        assertEquals(1, connections().size());
        JaasParticipantConnection connection = onlyConnection();
        assertEquals(doctorUser.getId(), connection.getParticipantUserId());
        assertEquals(RoleName.DOCTOR, connection.getParticipantRole());
    }

    // ---------------------------------------------------------------------------------------------
    // helpers
    // ---------------------------------------------------------------------------------------------

    private String doctorId() {
        return String.valueOf(doctorUser.getId());
    }

    private String patientId() {
        return String.valueOf(patient.getId());
    }

    private List<JaasParticipantConnection> connections() {
        return connectionRepository.findByVirtualSessionIdOrderByJoinedAtAsc(sessionId);
    }

    private JaasParticipantConnection onlyConnection() {
        List<JaasParticipantConnection> connections = connections();
        assertEquals(1, connections.size());
        return connections.get(0);
    }

    private JaasParticipantConnection connectionOf(String participantJid) {
        return connections().stream()
                .filter(connection -> participantJid.equals(connection.getParticipantJid()))
                .findFirst()
                .orElseThrow();
    }

    private void clearAll() {
        connectionRepository.deleteAll();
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

    /** Stores one participant event with the documented payload fields. */
    private JaasWebhookEvent storeEvent(String key, String eventType, String room,
                                        String meetingSessionId, String participantId,
                                        String participantJid, String jaasUserId,
                                        String disconnectReason, long eventTs) {
        String body = "{\"eventType\":\"" + eventType + "\",\"sessionId\":\"" + meetingSessionId
                + "\",\"data\":{\"name\":\"Test User\","
                + (jaasUserId == null ? "" : "\"id\":\"" + jaasUserId + "\",")
                + "\"participantId\":\"" + participantId + "\",\"participantJid\":\""
                + participantJid + "\""
                + (disconnectReason == null ? "" : ",\"disconnectReason\":\"" + disconnectReason + "\"")
                + "}}";
        JaasWebhookEvent event = new JaasWebhookEvent(key, eventType, eventTs, body);
        event.setAppId(APP_ID);
        event.setFqn(APP_ID + "/" + room);
        event.setRoomName(room);
        event.setSessionId(meetingSessionId);
        return eventRepository.saveAndFlush(event);
    }

    private void process(JaasWebhookEvent event) {
        String token = claimService.claim(event.getId()).orElseThrow();
        processor.process(event.getId(), token);
    }

    private JaasWebhookEvent reloadEvent(Long id) {
        return eventRepository.findById(id).orElseThrow();
    }
}
