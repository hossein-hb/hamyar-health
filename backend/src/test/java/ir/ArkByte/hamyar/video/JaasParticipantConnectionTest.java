package ir.ArkByte.hamyar.video;

import static org.junit.jupiter.api.Assertions.assertEquals;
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
 * Participant connection tracking of the JaaS inbox (P2-04), against a real database.
 *
 * <p>The class runs without a wrapping test transaction, because the processor opens its own: the
 * connection row and the {@code PROCESSED} status must commit together for these assertions to see
 * them, and a failed attempt must leave neither.</p>
 */
@DataJpaTest
@EnableConfigurationProperties(JaasProperties.class)
@Import({JaasWebhookEventProcessor.class, JaasWebhookClaimService.class,
        JaasRoomBindingHandler.class, JaasRoomBindingResolver.class,
        JaasParticipantConnectionHandler.class, JaasParticipantConnectionService.class,
        JaasParticipantIdentityResolver.class,
        MeetingUrlGenerator.class, JaasParticipantConnectionTest.TestConfig.class})
@Transactional(propagation = Propagation.NOT_SUPPORTED)
class JaasParticipantConnectionTest {

    private static final Instant NOW = Instant.parse("2026-01-15T10:00:00Z");
    private static final String APP_ID = "vpaas-magic-cookie-1fc542a3e4414a44b2611668195e2bfe";
    private static final String ROOM = "hamyar-" + "4f4910c3a94b4f6e8d1f0b2c3d4e5f60";
    private static final String UNKNOWN_ROOM = "hamyar-" + "0123456789abcdef0123456789abcdef";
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
    private Doctor doctor;
    private Long sessionId;

    @TestConfiguration(proxyBeanMethods = false)
    static class TestConfig {

        @Bean
        Clock participantConnectionClock() {
            return Clock.fixed(NOW, ZoneOffset.UTC);
        }

        @Bean
        ObjectMapper participantConnectionObjectMapper() {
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
            patient = user("connection-patient@example.com", "0012345678", "بیمار تست", patientRole);
            User doctorUser = user("connection-doctor@example.com", "0098765432", "دکتر تست",
                    doctorRole);
            Specialty specialty = specialtyRepository.save(new Specialty("قلب و عروق"));
            doctor = doctorRepository.save(new Doctor(doctorUser, specialty, "LIC-CONN-1"));

            Instant startAt = NOW.plusSeconds(3600);
            AvailabilitySlot slot = new AvailabilitySlot(doctor, startAt, startAt.plusSeconds(1800),
                    SlotSessionType.VIRTUAL);
            slot.setMeetingUrl(meetingUrlGenerator.url(ROOM));
            slotRepository.save(slot);

            Appointment appointment = new Appointment(patient, doctor, slot, startAt,
                    startAt.plusSeconds(1800), ConsultationType.VIRTUAL);
            appointment.setStatus(AppointmentStatus.CONFIRMED);
            appointmentRepository.save(appointment);

            sessionId = virtualSessionRepository.save(new VirtualSession(appointment)).getId();
        });
    }

    @Test
    @DisplayName("a valid PARTICIPANT_JOINED creates exactly one connection with its join time")
    void joinCreatesOneConnection() {
        JaasWebhookEvent join = storeEvent("key-join", "PARTICIPANT_JOINED", ROOM, MEETING_SESSION,
                PARTICIPANT_ID, PARTICIPANT_JID, null, 1000L);

        process(join);

        JaasWebhookEvent stored = reloadEvent(join.getId());
        assertEquals(JaasWebhookEventStatus.PROCESSED, stored.getStatus());
        assertEquals(sessionId, stored.getVirtualSessionId());
        assertEquals(NOW, stored.getProcessedAt());
        assertEquals(1, stored.getAttempts());
        assertNull(stored.getClaimToken());

        List<JaasParticipantConnection> connections = connections();
        assertEquals(1, connections.size());
        JaasParticipantConnection connection = connections.get(0);
        assertEquals(sessionId, connection.getVirtualSessionId());
        assertEquals(MEETING_SESSION, connection.getJaasSessionId());
        assertEquals(PARTICIPANT_ID, connection.getParticipantId());
        assertEquals(PARTICIPANT_JID, connection.getParticipantJid());
        assertEquals(Instant.ofEpochMilli(1000L), connection.getJoinedAt());
        assertNull(connection.getLeftAt());
        assertNull(connection.getDisconnectReason());
    }

    @Test
    @DisplayName("a PARTICIPANT_LEFT closes only the connection of its own participant")
    void leaveClosesTheExactConnection() {
        process(storeEvent("key-join-a", "PARTICIPANT_JOINED", ROOM, MEETING_SESSION,
                PARTICIPANT_ID, PARTICIPANT_JID, null, 1000L));
        process(storeEvent("key-join-b", "PARTICIPANT_JOINED", ROOM, MEETING_SESSION,
                "fc1ea14a", OTHER_JID, null, 1100L));

        process(storeEvent("key-leave-a", "PARTICIPANT_LEFT", ROOM, MEETING_SESSION,
                PARTICIPANT_ID, PARTICIPANT_JID, "left", 2000L));

        List<JaasParticipantConnection> connections = connections();
        assertEquals(2, connections.size());
        JaasParticipantConnection first = connectionOf(PARTICIPANT_JID);
        JaasParticipantConnection second = connectionOf(OTHER_JID);
        assertEquals(Instant.ofEpochMilli(2000L), first.getLeftAt());
        assertEquals("left", first.getDisconnectReason());
        assertNull(second.getLeftAt(), "a leave must never close another participant's connection");
        assertEquals(Instant.ofEpochMilli(1100L), second.getJoinedAt());
    }

    @Test
    @DisplayName("a duplicate JOIN keeps one row and the first join time")
    void duplicateJoinKeepsOneRow() {
        process(storeEvent("key-join-1", "PARTICIPANT_JOINED", ROOM, MEETING_SESSION,
                PARTICIPANT_ID, PARTICIPANT_JID, null, 1000L));
        process(storeEvent("key-join-2", "PARTICIPANT_JOINED", ROOM, MEETING_SESSION,
                PARTICIPANT_ID, PARTICIPANT_JID, null, 1000L));

        assertEquals(1, connections().size());
        assertEquals(Instant.ofEpochMilli(1000L), connections().get(0).getJoinedAt());
    }

    @Test
    @DisplayName("a duplicate LEAVE keeps one row, one leave time and one reason")
    void duplicateLeaveKeepsOneRow() {
        process(storeEvent("key-leave-join", "PARTICIPANT_JOINED", ROOM, MEETING_SESSION,
                PARTICIPANT_ID, PARTICIPANT_JID, null, 1000L));
        process(storeEvent("key-leave-1", "PARTICIPANT_LEFT", ROOM, MEETING_SESSION,
                PARTICIPANT_ID, PARTICIPANT_JID, "left", 2000L));
        process(storeEvent("key-leave-2", "PARTICIPANT_LEFT", ROOM, MEETING_SESSION,
                PARTICIPANT_ID, PARTICIPANT_JID, "left", 2000L));

        assertEquals(1, connections().size());
        assertEquals(Instant.ofEpochMilli(2000L), connections().get(0).getLeftAt());
        assertEquals("left", connections().get(0).getDisconnectReason());
    }

    @Test
    @DisplayName("a LEAVE that arrives before its JOIN records no join time")
    void leaveBeforeJoinKeepsNoJoinTime() {
        JaasWebhookEvent leave = storeEvent("key-orphan-leave", "PARTICIPANT_LEFT", ROOM,
                MEETING_SESSION, PARTICIPANT_ID, PARTICIPANT_JID, "left", 2000L);

        process(leave);

        assertEquals(JaasWebhookEventStatus.PROCESSED, reloadEvent(leave.getId()).getStatus());
        List<JaasParticipantConnection> connections = connections();
        assertEquals(1, connections.size());
        assertNull(connections.get(0).getJoinedAt(), "the leave must not invent a join time");
        assertEquals(Instant.ofEpochMilli(2000L), connections.get(0).getLeftAt());
        assertEquals("left", connections.get(0).getDisconnectReason());
    }

    @Test
    @DisplayName("an earlier JOIN reconciles the row of a LEAVE that arrived first")
    void earlierJoinReconcilesTheLeaveOnlyRow() {
        process(storeEvent("key-late-leave", "PARTICIPANT_LEFT", ROOM, MEETING_SESSION,
                PARTICIPANT_ID, PARTICIPANT_JID, "left", 2000L));

        JaasWebhookEvent join = storeEvent("key-earlier-join", "PARTICIPANT_JOINED", ROOM,
                MEETING_SESSION, PARTICIPANT_ID, PARTICIPANT_JID, null, 1000L);
        process(join);

        assertEquals(JaasWebhookEventStatus.PROCESSED, reloadEvent(join.getId()).getStatus());
        assertEquals(1, connections().size());
        assertEquals(Instant.ofEpochMilli(1000L), connections().get(0).getJoinedAt());
        assertEquals(Instant.ofEpochMilli(2000L), connections().get(0).getLeftAt());
    }

    @Test
    @DisplayName("a JOIN that is later than the recorded LEAVE is ignored, not merged")
    void joinAfterTheRecordedLeaveIsIgnored() {
        process(storeEvent("key-leave-closed", "PARTICIPANT_LEFT", ROOM, MEETING_SESSION,
                PARTICIPANT_ID, PARTICIPANT_JID, "left", 2000L));

        JaasWebhookEvent lateJoin = storeEvent("key-late-join", "PARTICIPANT_JOINED", ROOM,
                MEETING_SESSION, PARTICIPANT_ID, PARTICIPANT_JID, null, 3000L);
        process(lateJoin);

        JaasWebhookEvent stored = reloadEvent(lateJoin.getId());
        assertEquals(JaasWebhookEventStatus.IGNORED, stored.getStatus());
        assertEquals(sessionId, stored.getVirtualSessionId(), "the room binding is still recorded");
        assertEquals(1, connections().size());
        assertNull(connections().get(0).getJoinedAt(), "the older connection stays untouched");
        assertEquals(Instant.ofEpochMilli(2000L), connections().get(0).getLeftAt());
    }

    @Test
    @DisplayName("a new meeting session or a new jid is a separate connection, never a merge")
    void reconnectKeepsSeparateConnections() {
        process(storeEvent("key-session-1", "PARTICIPANT_JOINED", ROOM, MEETING_SESSION,
                PARTICIPANT_ID, PARTICIPANT_JID, null, 1000L));
        process(storeEvent("key-session-2", "PARTICIPANT_JOINED", ROOM, OTHER_MEETING_SESSION,
                PARTICIPANT_ID, PARTICIPANT_JID, null, 5000L));
        process(storeEvent("key-new-jid", "PARTICIPANT_JOINED", ROOM, MEETING_SESSION,
                PARTICIPANT_ID, OTHER_JID, null, 6000L));

        assertEquals(3, connections().size());
    }

    @Test
    @DisplayName("an event without a participant jid creates no connection and keeps its binding")
    void missingParticipantIdentityCreatesNoConnection() {
        String body = "{\"eventType\":\"PARTICIPANT_JOINED\",\"sessionId\":\"" + MEETING_SESSION
                + "\",\"data\":{\"participantId\":\"" + PARTICIPANT_ID + "\",\"id\":\"auth0|user-1\"}}";
        JaasWebhookEvent event = new JaasWebhookEvent("key-no-jid", "PARTICIPANT_JOINED", 1000L, body);
        event.setAppId(APP_ID);
        event.setFqn(APP_ID + "/" + ROOM);
        event.setRoomName(ROOM);
        event.setSessionId(MEETING_SESSION);
        eventRepository.saveAndFlush(event);

        process(event);

        assertEquals(JaasWebhookEventStatus.IGNORED, reloadEvent(event.getId()).getStatus());
        assertEquals(sessionId, reloadEvent(event.getId()).getVirtualSessionId());
        assertEquals(0, connections().size());
    }

    @Test
    @DisplayName("a participant event of an unknown room creates no connection at all")
    void unknownRoomCreatesNoConnection() {
        JaasWebhookEvent event = storeEvent("key-unknown-room", "PARTICIPANT_JOINED", UNKNOWN_ROOM,
                MEETING_SESSION, PARTICIPANT_ID, PARTICIPANT_JID, null, 1000L);

        process(event);

        assertEquals(JaasWebhookEventStatus.IGNORED, reloadEvent(event.getId()).getStatus());
        assertNull(reloadEvent(event.getId()).getVirtualSessionId());
        assertEquals(0, connections().size());
    }

    @Test
    @DisplayName("JOIN and LEAVE of one connection processed at the same time leave one valid row")
    void concurrentJoinAndLeaveLeaveOneRow() throws Exception {
        JaasWebhookEvent join = storeEvent("key-race-join", "PARTICIPANT_JOINED", ROOM,
                MEETING_SESSION, PARTICIPANT_ID, PARTICIPANT_JID, null, 1000L);
        JaasWebhookEvent leave = storeEvent("key-race-leave", "PARTICIPANT_LEFT", ROOM,
                MEETING_SESSION, PARTICIPANT_ID, PARTICIPANT_JID, "left", 2000L);

        CountDownLatch start = new CountDownLatch(1);
        ExecutorService executor = Executors.newFixedThreadPool(2);
        try {
            Callable<Void> first = () -> {
                start.await(5, TimeUnit.SECONDS);
                process(join);
                return null;
            };
            Callable<Void> second = () -> {
                start.await(5, TimeUnit.SECONDS);
                process(leave);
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

        assertEquals(JaasWebhookEventStatus.PROCESSED, reloadEvent(join.getId()).getStatus());
        assertEquals(JaasWebhookEventStatus.PROCESSED, reloadEvent(leave.getId()).getStatus());
        List<JaasParticipantConnection> connections = connections();
        assertEquals(1, connections.size());
        assertEquals(Instant.ofEpochMilli(1000L), connections.get(0).getJoinedAt());
        assertEquals(Instant.ofEpochMilli(2000L), connections.get(0).getLeftAt());
    }

    @Test
    @DisplayName("two JOINs of one connection processed at the same time create one row")
    void concurrentJoinsCreateOneRow() throws Exception {
        JaasWebhookEvent first = storeEvent("key-race-join-1", "PARTICIPANT_JOINED", ROOM,
                MEETING_SESSION, PARTICIPANT_ID, PARTICIPANT_JID, null, 1000L);
        JaasWebhookEvent second = storeEvent("key-race-join-2", "PARTICIPANT_JOINED", ROOM,
                MEETING_SESSION, PARTICIPANT_ID, PARTICIPANT_JID, null, 1200L);

        CountDownLatch start = new CountDownLatch(1);
        ExecutorService executor = Executors.newFixedThreadPool(2);
        try {
            Callable<Void> one = () -> {
                start.await(5, TimeUnit.SECONDS);
                process(first);
                return null;
            };
            Callable<Void> two = () -> {
                start.await(5, TimeUnit.SECONDS);
                process(second);
                return null;
            };
            List<Future<Void>> results = List.of(executor.submit(one), executor.submit(two));
            start.countDown();
            for (Future<Void> result : results) {
                result.get(20, TimeUnit.SECONDS);
            }
        } finally {
            executor.shutdownNow();
        }

        assertEquals(1, connections().size());
        assertEquals(Instant.ofEpochMilli(1000L), connections().get(0).getJoinedAt(),
                "the earliest join wins, whatever the processing order was");
    }

    @Test
    @DisplayName("a worker that lost the claim stores no connection")
    void lostClaimStoresNoConnection() {
        JaasWebhookEvent join = storeEvent("key-fence-join", "PARTICIPANT_JOINED", ROOM,
                MEETING_SESSION, PARTICIPANT_ID, PARTICIPANT_JID, null, 1000L);
        claimService.claim(join.getId()).orElseThrow();

        processor.process(join.getId(), "claim-of-another-worker");

        assertEquals(JaasWebhookEventStatus.PROCESSING, reloadEvent(join.getId()).getStatus());
        assertEquals(0, connections().size());
    }

    // ---------------------------------------------------------------------------------------------
    // helpers
    // ---------------------------------------------------------------------------------------------

    private List<JaasParticipantConnection> connections() {
        return connectionRepository.findByVirtualSessionIdOrderByJoinedAtAsc(sessionId);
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

    /** Stores one participant event with the exact identifiers of the documented payload. */
    private JaasWebhookEvent storeEvent(String key, String eventType, String room,
                                        String meetingSessionId, String participantId,
                                        String participantJid, String disconnectReason,
                                        long eventTs) {
        String body = "{\"eventType\":\"" + eventType + "\",\"sessionId\":\"" + meetingSessionId
                + "\",\"data\":{\"id\":\"auth0|test-user\",\"name\":\"Test User\","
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
