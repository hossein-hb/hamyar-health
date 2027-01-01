package ir.ArkByte.hamyar.video;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.Signature;
import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicLong;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import ir.ArkByte.hamyar.support.AbstractPostgresIntegrationTest;
import ir.ArkByte.hamyar.appointment.domain.Appointment;
import ir.ArkByte.hamyar.appointment.domain.AppointmentStatus;
import ir.ArkByte.hamyar.appointment.domain.ConsultationType;
import ir.ArkByte.hamyar.appointment.domain.VirtualSession;
import ir.ArkByte.hamyar.appointment.repository.AppointmentRepository;
import ir.ArkByte.hamyar.appointment.repository.VirtualSessionRepository;
import ir.ArkByte.hamyar.appointment.service.SessionService;
import ir.ArkByte.hamyar.auth.service.AccessTokenStore;
import ir.ArkByte.hamyar.auth.service.JwtAccessTokenIssuer;
import ir.ArkByte.hamyar.common.security.ActiveUserDirectory;
import ir.ArkByte.hamyar.doctor.domain.AvailabilitySlot;
import ir.ArkByte.hamyar.doctor.domain.Doctor;
import ir.ArkByte.hamyar.doctor.domain.DoctorVerificationStatus;
import ir.ArkByte.hamyar.doctor.domain.SlotSessionType;
import ir.ArkByte.hamyar.doctor.domain.Specialty;
import ir.ArkByte.hamyar.doctor.repository.AvailabilitySlotRepository;
import ir.ArkByte.hamyar.doctor.repository.DoctorRepository;
import ir.ArkByte.hamyar.doctor.repository.SpecialtyRepository;
import ir.ArkByte.hamyar.doctor.service.MeetingUrlGenerator;
import ir.ArkByte.hamyar.support.TestJaasKeys;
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
import ir.ArkByte.hamyar.video.service.JaasSignatureVerifier;
import ir.ArkByte.hamyar.video.service.JaasWebhookClaimService;
import ir.ArkByte.hamyar.video.service.JaasWebhookEventProcessor;
import ir.ArkByte.hamyar.video.service.JaasWebhookProcessingScheduler;
import jakarta.servlet.http.Cookie;
import tools.jackson.databind.ObjectMapper;

/**
 * End-to-end acceptance of the whole video-visit attendance flow (P2-11).
 *
 * <p>This class runs the real application: the full Spring context, the real security chain, the
 * real controllers, the real webhook intake, the real signature verifier, the real claim service,
 * the real processor, the real handlers and the real report service, against a real PostgreSQL with
 * Flyway applying V1 to V24. Only the parts outside the backend are replaced:</p>
 *
 * <ul>
 *   <li>the access-token codec and its Redis registry (Redis is not part of this flow);</li>
 *   <li>the clock, so the scenario is deterministic;</li>
 *   <li>SMTP, which the test context leaves on the logging stub.</li>
 * </ul>
 *
 * <p>Every request goes through {@code MockMvc}, so the JaaS endpoint is reached exactly as the
 * provider reaches it, with a real HMAC signature over the real body, and the report endpoint is
 * reached with the same authentication and authorization rules as production.</p>
 */
@SpringBootTest(properties = {
        "spring.flyway.enabled=true",
        "spring.jpa.hibernate.ddl-auto=validate",
        // No profile is active here, so the payment module needs its explicit opt-in to provide a
        // gateway bean; otherwise the full application context cannot start.
        "hamyar.payment.mock.enabled=true",
        "hamyar.jaas.enabled=true",
        "hamyar.jaas.app-id=vpaas-magic-cookie-1fc542a3e4414a44b2611668195e2bfe",
        "hamyar.jaas.api-key-id=vpaas-magic-cookie-1fc542a3e4414a44b2611668195e2bfe/4f4910",
        "hamyar.jaas.jwt-ttl-seconds=3600",
        "hamyar.jaas.webhook-secret=whsec_p2_11_acceptance_only",
        "hamyar.jaas.webhook-timestamp-tolerance-seconds=300",
        "hamyar.jaas.webhook-processing-max-attempts=3",
        "hamyar.jaas.webhook-processing-claim-lease-seconds=300",
        "hamyar.jaas.webhook-processing-retry-base-seconds=30",
        // The poll loop must not race the deterministic calls this test makes.
        "hamyar.jaas.webhook-processing-initial-delay-ms=3600000",
        "hamyar.jaas.webhook-processing-interval-ms=3600000",
        "hamyar.reminder.dispatch-initial-delay-ms=3600000",
        "hamyar.reminder.dispatch-interval-ms=3600000"
})
@AutoConfigureMockMvc
@Transactional(propagation = Propagation.NOT_SUPPORTED)
class JaasAttendanceEndToEndAcceptanceTest extends AbstractPostgresIntegrationTest {

    private static final String APP_ID = "vpaas-magic-cookie-1fc542a3e4414a44b2611668195e2bfe";
    private static final String OTHER_APP_ID =
            "vpaas-magic-cookie-0000000000000000000000000000ffff";
    private static final String SECRET = "whsec_p2_11_acceptance_only";

    private static final String MEETING_SESSION = "bcf942bf-e274-4a2b-bd7d-b34c44106add";
    private static final String TOKEN_DOCTOR = "e2e-doctor-token";
    private static final String TOKEN_PATIENT = "e2e-patient-token";
    private static final String TOKEN_OTHER_DOCTOR = "e2e-other-doctor-token";
    private static final String TOKEN_OTHER_PATIENT = "e2e-other-patient-token";
    private static final String CSRF_TOKEN = "e2e-csrf-token";
    private static final AtomicLong FIXTURE_SEQUENCE = new AtomicLong();

    private static final Instant NOW = Instant.parse("2026-12-11T09:55:00Z");
    private static final Instant START = Instant.parse("2026-12-11T10:00:00Z");
    private static final Instant END = Instant.parse("2026-12-11T10:30:00Z");

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private JaasProperties properties;
    @Autowired private JaasWebhookProcessingScheduler scheduler;
    @Autowired private JaasWebhookClaimService claimService;
    @Autowired private JaasWebhookEventProcessor processor;
    @Autowired private SessionService sessionService;
    @Autowired private MeetingUrlGenerator meetingUrlGenerator;
    @Autowired private JaasWebhookEventRepository eventRepository;
    @Autowired private JaasParticipantConnectionRepository connectionRepository;
    @Autowired private AppointmentRepository appointmentRepository;
    @Autowired private VirtualSessionRepository sessionRepository;
    @Autowired private AvailabilitySlotRepository slotRepository;
    @Autowired private DoctorRepository doctorRepository;
    @Autowired private SpecialtyRepository specialtyRepository;
    @Autowired private UserRepository userRepository;
    @Autowired private RoleRepository roleRepository;
    @Autowired private JdbcTemplate jdbcTemplate;

    @MockitoBean private JwtAccessTokenIssuer accessTokenIssuer;
    @MockitoBean private AccessTokenStore accessTokenStore;
    @MockitoBean private ActiveUserDirectory activeUserDirectory;
    @MockitoBean private Clock clock;

    private Instant now;
    private String room;
    private String otherRoom;

    private User patient;
    private User doctorUser;
    private User otherPatient;
    private User otherDoctorUser;
    private Doctor doctor;
    private AvailabilitySlot slot;
    private Appointment appointment;
    private VirtualSession session;

    @DynamicPropertySource
    static void postgresProperties(DynamicPropertyRegistry registry) {
        registerPostgresProperties(registry);
        // The key exists only in the test JVM, never in the repository.
        registry.add("hamyar.jaas.private-key", TestJaasKeys::pem);
    }

    // ---------------------------------------------------------------------------------------------
    // setup
    // ---------------------------------------------------------------------------------------------

    @BeforeEach
    void seedAVisit() {
        now = NOW;
        ensureZeroCommissionPolicy();

        lenient().when(clock.instant()).thenAnswer(invocation -> now);
        lenient().when(accessTokenStore.isActive(any())).thenReturn(true);
        lenient().when(activeUserDirectory.isActive(any())).thenReturn(true);
        lenient().when(activeUserDirectory.isActive((Long) any())).thenReturn(true);

        Role patientRole = roleRepository.findByName(RoleName.PATIENT).orElseThrow();
        Role doctorRole = roleRepository.findByName(RoleName.DOCTOR).orElseThrow();
        long fixtureNumber = FIXTURE_SEQUENCE.incrementAndGet();
        String suffix = fixtureNumber + "-" + UUID.randomUUID();
        room = meetingUrlGenerator.newRoom();
        otherRoom = meetingUrlGenerator.newRoom();
        long nationalIdBase = 8_000_000_000L
                + Math.floorMod(UUID.randomUUID().getMostSignificantBits(), 100_000_000L) * 10;

        patient = user("e2e-patient-" + suffix + "@example.com", Long.toString(nationalIdBase + 1),
                "بیمار تست", patientRole);
        doctorUser = user("e2e-doctor-" + suffix + "@example.com", Long.toString(nationalIdBase + 2),
                "دکتر تست", doctorRole);
        otherPatient = user("e2e-other-patient-" + suffix + "@example.com",
                Long.toString(nationalIdBase + 3), "بیمار دیگر", patientRole);
        otherDoctorUser = user("e2e-other-doctor-" + suffix + "@example.com",
                Long.toString(nationalIdBase + 4), "دکتر دیگر", doctorRole);

        Specialty specialty = specialtyRepository.save(new Specialty("E2E Cardiology " + suffix));
        doctor = new Doctor(doctorUser, specialty, "E2E-LIC-" + suffix);
        doctor.setVerificationStatus(DoctorVerificationStatus.VERIFIED);
        doctor.setVerifiedAt(NOW);
        doctor.setFeeInPerson(new BigDecimal("500000.00"));
        doctor.setFeeVirtual(new BigDecimal("400000.00"));
        doctorRepository.save(doctor);

        slot = new AvailabilitySlot(doctor, START, END, SlotSessionType.VIRTUAL);
        slot.setMeetingUrl(meetingUrlGenerator.url(room));
        slot.setOpen(false);
        slotRepository.save(slot);

        appointment = new Appointment(patient, doctor, slot, START, END,
                ConsultationType.VIRTUAL);
        appointment.setStatus(AppointmentStatus.CONFIRMED);
        appointmentRepository.save(appointment);
        // The real booking hook creates the session row and settles the managed room.
        sessionService.openIfVirtual(appointment);
        session = sessionRepository.findByAppointmentId(appointment.getId()).orElseThrow();

        stubToken(TOKEN_DOCTOR, doctorUser.getId(), RoleName.DOCTOR);
        stubToken(TOKEN_PATIENT, patient.getId(), RoleName.PATIENT);
        stubToken(TOKEN_OTHER_DOCTOR, otherDoctorUser.getId(), RoleName.DOCTOR);
        stubToken(TOKEN_OTHER_PATIENT, otherPatient.getId(), RoleName.PATIENT);
    }

    @AfterEach
    void cleanVideoFixtures() {
        if (doctor == null) {
            return;
        }
        Long doctorId = doctor.getId();
        Integer specialtyId = doctor.getSpecialty().getId();
        String appointmentIds = "select id from appointments where doctor_id = ?";
        String sessionIds = "select id from virtual_sessions where appointment_id in ("
                + appointmentIds + ")";

        jdbcTemplate.update("delete from jaas_participant_connections where virtual_session_id in ("
                + sessionIds + ")", doctorId);
        jdbcTemplate.update("delete from jaas_webhook_events where idempotency_key like 'e2e-%' "
                + "or virtual_session_id in (" + sessionIds + ")", doctorId);
        Boolean hasCancellation = jdbcTemplate.queryForObject("select exists (select 1 "
                + "from appointment_cancellations where appointment_id in (" + appointmentIds + "))",
                Boolean.class, doctorId);
        if (Boolean.TRUE.equals(hasCancellation)) {
            return;
        }
        jdbcTemplate.update("delete from reminders where appointment_id in (" + appointmentIds + ")",
                doctorId);
        jdbcTemplate.update("delete from notifications where entity_type = 'APPOINTMENT' "
                + "and entity_id in (" + appointmentIds + ")", doctorId);
        jdbcTemplate.update("delete from virtual_sessions where appointment_id in (" + appointmentIds + ")",
                doctorId);
        jdbcTemplate.update("delete from appointments where rescheduled_from_id in ("
                + appointmentIds + ")", doctorId);
        jdbcTemplate.update("delete from appointments where doctor_id = ?", doctorId);
        jdbcTemplate.update("delete from availability_slots where doctor_id = ?", doctorId);
        jdbcTemplate.update("delete from doctors where id = ?", doctorId);
        jdbcTemplate.update("delete from specialties where id = ?", specialtyId);
    }

    // ---------------------------------------------------------------------------------------------
    // the main acceptance journey
    // ---------------------------------------------------------------------------------------------

    @Test
    @DisplayName("a signed webhook flow produces a complete attendance report and a duplicate changes nothing")
    void fullJourneyFromSignedWebhookToCompleteReport() throws Exception {
        // Stage B: both parties receive a real signed token from the real session endpoint.
        String doctorSession = sessionBody(appointment.getId(), TOKEN_DOCTOR);
        String patientSession = sessionBody(appointment.getId(), TOKEN_PATIENT);

        String room = (String) json(doctorSession, "$.meeting.room");
        assertEquals(this.room, room, "the session endpoint reports the managed room");
        assertEquals(room, json(patientSession, "$.meeting.room"),
                "both parties of the visit enter the same room");
        assertEquals(APP_ID, json(doctorSession, "$.meeting.appId"));

        assertJaasToken((String) json(doctorSession, "$.meeting.token"),
                doctorUser.getId(), room, true);
        assertJaasToken((String) json(patientSession, "$.meeting.token"),
                patient.getId(), room, false);

        // Stage C: six required deliveries plus the two patient connections.
        deliverAndExpectAccepted("e2e-room-created",
                roomEvent("e2e-room-created", "ROOM_CREATED", room, at(1)));
        deliverAndExpectAccepted("e2e-doc-join",
                participantEvent("e2e-doc-join", "PARTICIPANT_JOINED", room, at(2),
                        String.valueOf(doctorUser.getId()), "doc-pid-1", "doc-1@8x8.vc"));
        deliverAndExpectAccepted("e2e-pat-join",
                participantEvent("e2e-pat-join", "PARTICIPANT_JOINED", room, at(5),
                        String.valueOf(patient.getId()), "pat-pid-1", "pat-1@8x8.vc"));
        deliverAndExpectAccepted("e2e-pat-join-2",
                participantEvent("e2e-pat-join-2", "PARTICIPANT_JOINED", room, at(10),
                        String.valueOf(patient.getId()), "pat-pid-2", "pat-2@8x8.vc"));
        deliverAndExpectAccepted("e2e-pat-left-2",
                participantEvent("e2e-pat-left-2", "PARTICIPANT_LEFT", room, at(15),
                        String.valueOf(patient.getId()), "pat-pid-2", "pat-2@8x8.vc"));
        deliverAndExpectAccepted("e2e-pat-left-1",
                participantEvent("e2e-pat-left-1", "PARTICIPANT_LEFT", room, at(22),
                        String.valueOf(patient.getId()), "pat-pid-1", "pat-1@8x8.vc"));
        deliverAndExpectAccepted("e2e-doc-left",
                participantEvent("e2e-doc-left", "PARTICIPANT_LEFT", room, at(25),
                        String.valueOf(doctorUser.getId()), "doc-pid-1", "doc-1@8x8.vc"));
        deliverAndExpectAccepted("e2e-room-destroyed",
                roomEvent("e2e-room-destroyed", "ROOM_DESTROYED", room, at(26)));

        // Before processing: nothing is applied and the report says so.
        String beforeProcessing = report(appointment.getId(), TOKEN_PATIENT);
        assertEquals("INCOMPLETE", json(beforeProcessing, "$.reportStatus"));
        assertEquals(8, number(beforeProcessing, "$.webhookProcessing.pendingCount"));
        assertEquals(0, number(beforeProcessing, "$.participants[0].connectionCount"));
        assertEquals(0, number(beforeProcessing, "$.participants[1].connectionCount"));

        // Stage 4: the real poll loop claims and processes every due event.
        scheduler.processPendingEvents();

        for (String key : List.of("e2e-room-created", "e2e-doc-join", "e2e-pat-join",
                "e2e-pat-join-2", "e2e-pat-left-2", "e2e-pat-left-1", "e2e-doc-left",
                "e2e-room-destroyed")) {
            JaasWebhookEvent stored = eventOf(key);
            assertEquals(JaasWebhookEventStatus.PROCESSED, stored.getStatus(), key);
            assertEquals(session.getId(), stored.getVirtualSessionId(), key);
            assertEquals(1, stored.getAttempts(), key);
            assertNotNull(stored.getProcessedAt(), key);
            assertNull(stored.getClaimToken(), key);
        }

        // Stage 9: the identity is the verified data.id, never participantId or the JID.
        List<JaasParticipantConnection> connections =
                connectionRepository.findByVirtualSessionIdOrderByJoinedAtAsc(session.getId());
        assertEquals(3, connections.size());
        assertTrue(connections.stream().anyMatch(row -> doctorUser.getId()
                .equals(row.getParticipantUserId()) && row.getParticipantRole() == RoleName.DOCTOR));
        assertEquals(2, connections.stream().filter(row -> patient.getId()
                .equals(row.getParticipantUserId())
                && row.getParticipantRole() == RoleName.PATIENT).count());

        // Session completion: the doctor ends the visit after it has started.
        now = START.plusSeconds(27 * 60);
        mockMvc.perform(patch("/appointments/{id}/complete", appointment.getId())
                        .with(bearer(TOKEN_DOCTOR)).with(csrf()))
                .andExpect(status().isOk());

        String complete = report(appointment.getId(), TOKEN_DOCTOR);
        assertEquals("COMPLETE", json(complete, "$.reportStatus"));
        assertEquals(session.getId(), ((Number) json(complete, "$.virtualSessionId")).longValue());
        assertEquals(1800, number(complete, "$.scheduledDurationSeconds"));
        assertEquals(0, number(complete, "$.webhookProcessing.pendingCount"));
        assertEquals(8, number(complete, "$.webhookProcessing.processedCount"));
        assertEquals(0, number(complete, "$.unresolvedConnectionCount"));

        assertEquals("DOCTOR", json(complete, "$.participants[0].role"));
        assertEquals("2026-12-11T10:02:00Z", json(complete, "$.participants[0].firstJoinAt"));
        assertEquals("2026-12-11T10:25:00Z", json(complete, "$.participants[0].lastLeaveAt"));
        assertEquals(1380, number(complete, "$.participants[0].attendedDurationSeconds"));
        assertEquals(76.67, decimal(complete, "$.participants[0].attendancePercentage"));
        assertEquals(1, number(complete, "$.participants[0].connectionCount"));

        assertEquals("PATIENT", json(complete, "$.participants[1].role"));
        assertEquals("2026-12-11T10:05:00Z", json(complete, "$.participants[1].firstJoinAt"));
        assertEquals("2026-12-11T10:22:00Z", json(complete, "$.participants[1].lastLeaveAt"));
        assertEquals(1020, number(complete, "$.participants[1].attendedDurationSeconds"),
                "the two overlapping patient connections count once");
        assertEquals(56.67, decimal(complete, "$.participants[1].attendancePercentage"));
        assertEquals(2, number(complete, "$.participants[1].connectionCount"));

        // The response carries no internal video data.
        for (String forbidden : List.of("participantId", "participantJid", "rawBody", "token",
                "webhookSecret", "signature", "\"room\"", "\"meeting\"", "8x8.vc")) {
            assertFalse(complete.contains(forbidden), "the report must not expose " + forbidden);
        }

        // Section 4: a duplicate delivery changes nothing.
        long events = eventRepository.count();
        long connectionsBefore = connectionRepository.count();
        deliverAndExpectAccepted("e2e-doc-join",
                participantEvent("e2e-doc-join", "PARTICIPANT_JOINED", room, at(2),
                        String.valueOf(doctorUser.getId()), "doc-pid-1", "doc-1@8x8.vc"));
        assertEquals(events, eventRepository.count(), "a duplicate is not stored twice");
        assertEquals(connectionsBefore, connectionRepository.count(),
                "a duplicate creates no connection");

        String afterDuplicate = report(appointment.getId(), TOKEN_PATIENT);
        assertEquals(json(complete, "$.reportStatus"), json(afterDuplicate, "$.reportStatus"));
        assertEquals(number(complete, "$.participants[0].attendedDurationSeconds"),
                number(afterDuplicate, "$.participants[0].attendedDurationSeconds"));
        assertEquals(number(complete, "$.webhookProcessing.processedCount"),
                number(afterDuplicate, "$.webhookProcessing.processedCount"));
    }

    // ---------------------------------------------------------------------------------------------
    // ordering and idempotency
    // ---------------------------------------------------------------------------------------------

    @Test
    @DisplayName("a leave delivered and processed before its join still gives one valid connection")
    void deliveryOrderDoesNotChangeTheConnection() throws Exception {
        String room = meetingUrlGenerator.url(this.room);
        assertTrue(room.endsWith("/" + this.room));

        // The leave arrives first and is processed first, exactly as delivered.
        deliverAndExpectAccepted("e2e-order-left",
                participantEvent("e2e-order-left", "PARTICIPANT_LEFT", this.room, at(25),
                        String.valueOf(doctorUser.getId()), "doc-pid-1", "doc-1@8x8.vc"));
        deliverAndExpectAccepted("e2e-order-join",
                participantEvent("e2e-order-join", "PARTICIPANT_JOINED", this.room, at(2),
                        String.valueOf(doctorUser.getId()), "doc-pid-1", "doc-1@8x8.vc"));

        claimAndProcess(eventOf("e2e-order-left").getId());
        claimAndProcess(eventOf("e2e-order-join").getId());

        JaasParticipantConnection connection =
                connectionRepository.findByVirtualSessionIdOrderByJoinedAtAsc(session.getId())
                        .getFirst();
        assertEquals(at(2), connection.getJoinedAt());
        assertEquals(at(25), connection.getLeftAt());
        assertEquals(doctorUser.getId(), connection.getParticipantUserId());

        String body = report(appointment.getId(), TOKEN_DOCTOR);
        assertEquals("2026-12-11T10:02:00Z", json(body, "$.participants[0].firstJoinAt"));
        assertEquals("2026-12-11T10:25:00Z", json(body, "$.participants[0].lastLeaveAt"));
        assertEquals(1380, number(body, "$.participants[0].attendedDurationSeconds"));
    }

    @Test
    @DisplayName("an open connection is visible and adds no duration")
    void openConnectionIsVisibleAndAddsNoDuration() throws Exception {
        deliverAndExpectAccepted("e2e-open-join",
                participantEvent("e2e-open-join", "PARTICIPANT_JOINED", room, at(2),
                        String.valueOf(patient.getId()), "pat-pid-1", "pat-1@8x8.vc"));
        scheduler.processPendingEvents();

        String body = report(appointment.getId(), TOKEN_PATIENT);

        assertEquals("INCOMPLETE", json(body, "$.reportStatus"));
        assertEquals(1, number(body, "$.participants[1].openConnectionCount"));
        assertEquals(0, number(body, "$.participants[1].attendedDurationSeconds"));
    }

    @Test
    @DisplayName("a user id that names no party is stored as an unresolved connection")
    void unknownParticipantIsNeverGuessed() throws Exception {
        deliverAndExpectAccepted("e2e-unknown-join",
                participantEvent("e2e-unknown-join", "PARTICIPANT_JOINED", room, at(2),
                        "999999999", "stranger-pid", "stranger@8x8.vc"));
        scheduler.processPendingEvents();

        String body = report(appointment.getId(), TOKEN_PATIENT);

        assertEquals("INCOMPLETE", json(body, "$.reportStatus"));
        assertEquals(1, number(body, "$.unresolvedConnectionCount"));
        assertEquals(0, number(body, "$.participants[0].connectionCount"));
        assertEquals(0, number(body, "$.participants[1].connectionCount"));
    }

    @Test
    @DisplayName("one account on both sides of the appointment gives no participant summary")
    void oneAccountOnBothSidesIsAmbiguous() throws Exception {
        AvailabilitySlot ambiguousSlot = new AvailabilitySlot(doctor, START.plusSeconds(86400),
                END.plusSeconds(86400), SlotSessionType.VIRTUAL);
        ambiguousSlot.setMeetingUrl(meetingUrlGenerator.url(otherRoom));
        ambiguousSlot.setOpen(false);
        slotRepository.save(ambiguousSlot);
        Appointment ambiguous = new Appointment(doctorUser, doctor, ambiguousSlot,
                ambiguousSlot.getStartAt(), ambiguousSlot.getEndAt(), ConsultationType.VIRTUAL);
        ambiguous.setStatus(AppointmentStatus.CONFIRMED);
        appointmentRepository.save(ambiguous);
        sessionService.openIfVirtual(ambiguous);

        deliverAndExpectAccepted("e2e-ambiguous-identity",
                participantEvent("e2e-ambiguous-identity", "PARTICIPANT_JOINED", otherRoom,
                        at(2), String.valueOf(doctorUser.getId()), "doc-pid-1",
                        "doc-1@8x8.vc"));
        scheduler.processPendingEvents();

        String body = report(ambiguous.getId(), TOKEN_DOCTOR);
        assertTrue(((List<?>) json(body, "$.participants")).isEmpty(),
                "one account on both sides gives no participant summary");
        assertEquals("INCOMPLETE", json(body, "$.reportStatus"));
        assertEquals(1, number(body, "$.unresolvedConnectionCount"));
    }

    // ---------------------------------------------------------------------------------------------
    // webhook-aware report
    // ---------------------------------------------------------------------------------------------

    @Test
    @DisplayName("pending, processing, retry-waiting and failed events all keep the report incomplete")
    void everyQueueStateKeepsTheReportIncomplete() throws Exception {
        deliverAndExpectAccepted("e2e-state-room",
                roomEvent("e2e-state-room", "ROOM_CREATED", room, at(1)));
        deliverAndExpectAccepted("e2e-state-doc",
                participantEvent("e2e-state-doc", "PARTICIPANT_JOINED", room, at(2),
                        String.valueOf(doctorUser.getId()), "doc-pid-1", "doc-1@8x8.vc"));
        deliverAndExpectAccepted("e2e-state-pat",
                participantEvent("e2e-state-pat", "PARTICIPANT_JOINED", room, at(3),
                        String.valueOf(patient.getId()), "pat-pid-1", "pat-1@8x8.vc"));
        deliverAndExpectAccepted("e2e-state-destroyed",
                roomEvent("e2e-state-destroyed", "ROOM_DESTROYED", room, at(26)));

        String pending = report(appointment.getId(), TOKEN_PATIENT);
        assertEquals(4, number(pending, "$.webhookProcessing.pendingCount"));
        assertEquals("INCOMPLETE", json(pending, "$.reportStatus"));

        // One worker owns one event.
        JaasWebhookEvent roomEvent = eventOf("e2e-state-room");
        String roomClaim = claimService.claim(roomEvent.getId()).orElseThrow();
        String processing = report(appointment.getId(), TOKEN_PATIENT);
        assertEquals(1, number(processing, "$.webhookProcessing.processingCount"));
        assertEquals(3, number(processing, "$.webhookProcessing.pendingCount"));
        assertEquals("INCOMPLETE", json(processing, "$.reportStatus"));
        processor.process(roomEvent.getId(), roomClaim);

        // A failed attempt waits for its retry.
        JaasWebhookEvent docEvent = eventOf("e2e-state-doc");
        String docClaim = claimService.claim(docEvent.getId()).orElseThrow();
        claimService.recordFailure(docEvent.getId(), docClaim);
        String retrying = report(appointment.getId(), TOKEN_PATIENT);
        assertEquals(1, number(retrying, "$.webhookProcessing.retryWaitingCount"));
        assertEquals(1, number(retrying, "$.webhookProcessing.processedCount"));
        assertEquals("INCOMPLETE", json(retrying, "$.reportStatus"));

        // A spent attempt budget is terminal and still not a complete report; the real retry
        // path spends the budget, one due attempt at a time.
        JaasWebhookEvent patientEvent = eventOf("e2e-state-pat");
        for (int attempt = 0; attempt < properties.getWebhookProcessingMaxAttempts(); attempt++) {
            // The back-off doubles, so step past the longest delay of the configured budget.
            now = now.plusSeconds(120);
            String patientClaim = claimService.claim(patientEvent.getId()).orElseThrow();
            claimService.recordFailure(patientEvent.getId(), patientClaim);
        }
        assertEquals(JaasWebhookEventStatus.FAILED, eventOf("e2e-state-pat").getStatus());

        String failed = report(appointment.getId(), TOKEN_PATIENT);
        assertEquals(1, number(failed, "$.webhookProcessing.failedCount"));
        assertEquals("INCOMPLETE", json(failed, "$.reportStatus"));

        // The retry becomes due with the next clock tick and settles; the terminal FAILED stays.
        now = now.plusSeconds(31);
        scheduler.processPendingEvents();

        String settled = report(appointment.getId(), TOKEN_PATIENT);
        assertEquals(0, number(settled, "$.webhookProcessing.retryWaitingCount"));
        assertEquals(1, number(settled, "$.webhookProcessing.failedCount"));
        assertEquals("INCOMPLETE", json(settled, "$.reportStatus"),
                "a terminal FAILED event never completes the report");
        assertEquals(1, number(settled, "$.participants[0].connectionCount"));
    }

    // ---------------------------------------------------------------------------------------------
    // security contract of the intake
    // ---------------------------------------------------------------------------------------------

    @Test
    @DisplayName("the webhook endpoint keeps its documented status codes and stores nothing on failure")
    void webhookSecurityContract() throws Exception {
        String body = objectMapper.writeValueAsString(
                roomEvent("e2e-sec-room", "ROOM_CREATED", room, at(1)));

        // Wrong signature.
        mockMvc.perform(post("/webhooks/jaas").contentType(MediaType.APPLICATION_JSON)
                        .content(body)
                        .header(JaasSignatureVerifier.SIGNATURE_HEADER,
                                "t=" + now.getEpochSecond() + ",v1=" + Base64.getEncoder()
                                        .encodeToString(new byte[32])))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("AUTH-013"));

        // Expired timestamp.
        mockMvc.perform(post("/webhooks/jaas").contentType(MediaType.APPLICATION_JSON)
                        .content(body)
                        .header(JaasSignatureVerifier.SIGNATURE_HEADER,
                                signature(body, now.minusSeconds(400).getEpochSecond())))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("AUTH-013"));

        // Malformed JSON, correctly signed.
        String broken = "{\"idempotencyKey\":\"e2e-sec-broken\",\"eventType\":}";
        mockMvc.perform(post("/webhooks/jaas").contentType(MediaType.APPLICATION_JSON)
                        .content(broken)
                        .header(JaasSignatureVerifier.SIGNATURE_HEADER,
                                signature(broken, now.getEpochSecond())))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VAL-001"));

        // A non-JSON content type.
        mockMvc.perform(post("/webhooks/jaas").contentType(MediaType.TEXT_PLAIN).content(body)
                        .header(JaasSignatureVerifier.SIGNATURE_HEADER,
                                signature(body, now.getEpochSecond())))
                .andExpect(status().isUnsupportedMediaType())
                .andExpect(jsonPath("$.code").value("VAL-002"));

        // A body over the 100 KB limit.
        String oversized = "{\"idempotencyKey\":\"e2e-sec-big\",\"eventType\":\"ROOM_CREATED\","
                + "\"timestamp\":" + at(1).toEpochMilli() + ",\"data\":{\"pad\":\""
                + "x".repeat(100 * 1024) + "\"}}";
        mockMvc.perform(post("/webhooks/jaas").contentType(MediaType.APPLICATION_JSON)
                        .content(oversized)
                        .header(JaasSignatureVerifier.SIGNATURE_HEADER,
                                signature(oversized, now.getEpochSecond())))
                .andExpect(status().isContentTooLarge())
                .andExpect(jsonPath("$.code").value("VAL-003"));

        // No secret configured: nothing is trusted.
        properties.setWebhookSecret("");
        try {
            mockMvc.perform(post("/webhooks/jaas").contentType(MediaType.APPLICATION_JSON)
                            .content(body)
                            .header(JaasSignatureVerifier.SIGNATURE_HEADER,
                                    signature(body, now.getEpochSecond())))
                    .andExpect(status().isServiceUnavailable())
                    .andExpect(jsonPath("$.code").value("SRV-002"));
        } finally {
            properties.setWebhookSecret(SECRET);
        }

        assertEquals(0, eventRepository.count(), "a rejected delivery is never stored");

        // A correctly signed delivery is accepted once, and its repeat is idempotent.
        deliverAndExpectAccepted("e2e-sec-room",
                roomEvent("e2e-sec-room", "ROOM_CREATED", room, at(1)));
        deliverAndExpectAccepted("e2e-sec-room",
                roomEvent("e2e-sec-room", "ROOM_CREATED", room, at(1)));
        assertEquals(1, eventRepository.count());

        // CSRF still protects the other state-changing routes.
        mockMvc.perform(post("/notifications/read-all").with(bearer(TOKEN_PATIENT)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("AUTH-011"));
    }

    // ---------------------------------------------------------------------------------------------
    // room binding and identity boundaries
    // ---------------------------------------------------------------------------------------------

    @Test
    @DisplayName("another tenant, a mismatched fqn and an unknown room are never bound")
    void unrelatedRoomIdentitiesAreIgnored() throws Exception {
        deliverAndExpectAccepted("e2e-tenant",
                roomEventForApp("e2e-tenant", "ROOM_CREATED", OTHER_APP_ID, room, at(1)));
        deliverAndExpectAccepted("e2e-fqn",
                envelope("e2e-fqn", "PARTICIPANT_JOINED", APP_ID, OTHER_APP_ID + "/" + room,
                        at(2), participantData(String.valueOf(doctorUser.getId()), "d-1",
                                "d-1@8x8.vc")));
        deliverAndExpectAccepted("e2e-unknown-room",
                participantEvent("e2e-unknown-room", "PARTICIPANT_JOINED", otherRoom, at(3),
                        String.valueOf(doctorUser.getId()), "d-2", "d-2@8x8.vc"));

        scheduler.processPendingEvents();

        for (String key : List.of("e2e-tenant", "e2e-fqn", "e2e-unknown-room")) {
            assertEquals(JaasWebhookEventStatus.IGNORED, eventOf(key).getStatus(), key);
            assertNull(eventOf(key).getVirtualSessionId(), key);
        }
        assertEquals(0, connectionRepository.count());

        // A valid room of a second visit binds to that visit, not to the first one.
        Appointment second = secondVisit(otherRoom, START.plusSeconds(86400));
        VirtualSession secondSession = sessionRepository.findByAppointmentId(second.getId())
                .orElseThrow();
        deliverAndExpectAccepted("e2e-second-room",
                roomEvent("e2e-second-room", "ROOM_CREATED", otherRoom, at(1)));
        scheduler.processPendingEvents();

        assertEquals(JaasWebhookEventStatus.PROCESSED, eventOf("e2e-second-room").getStatus());
        assertEquals(secondSession.getId(), eventOf("e2e-second-room").getVirtualSessionId());
    }

    @Test
    @DisplayName("an ambiguous room binds nothing even when both sessions are live")
    void ambiguousRoomIsIgnored() throws Exception {
        // A second slot with the same stored URL makes the room ambiguous.
        AvailabilitySlot twin = new AvailabilitySlot(doctor, START.plusSeconds(86400),
                END.plusSeconds(86400), SlotSessionType.VIRTUAL);
        twin.setMeetingUrl(meetingUrlGenerator.url(room));
        twin.setOpen(false);
        slotRepository.save(twin);
        Appointment twinVisit = new Appointment(patient, doctor, twin, twin.getStartAt(),
                twin.getEndAt(), ConsultationType.VIRTUAL);
        twinVisit.setStatus(AppointmentStatus.CONFIRMED);
        appointmentRepository.save(twinVisit);
        sessionService.openIfVirtual(twinVisit);

        deliverAndExpectAccepted("e2e-ambiguous-room",
                roomEvent("e2e-ambiguous-room", "ROOM_CREATED", room, at(1)));
        scheduler.processPendingEvents();

        assertEquals(JaasWebhookEventStatus.IGNORED, eventOf("e2e-ambiguous-room").getStatus());
        assertNull(eventOf("e2e-ambiguous-room").getVirtualSessionId());
    }

    // ---------------------------------------------------------------------------------------------
    // authorization and response hygiene
    // ---------------------------------------------------------------------------------------------

    @Test
    @DisplayName("only the two parties read the report; a stranger and an anonymous caller learn nothing")
    void attendanceReportAuthorization() throws Exception {
        mockMvc.perform(get("/appointments/{id}/attendance-report", appointment.getId())
                        .with(bearer(TOKEN_DOCTOR)))
                .andExpect(status().isOk());
        mockMvc.perform(get("/appointments/{id}/attendance-report", appointment.getId())
                        .with(bearer(TOKEN_PATIENT)))
                .andExpect(status().isOk());

        mockMvc.perform(get("/appointments/{id}/attendance-report", appointment.getId())
                        .with(bearer(TOKEN_OTHER_DOCTOR)))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("RES-001"));
        mockMvc.perform(get("/appointments/{id}/attendance-report", appointment.getId())
                        .with(bearer(TOKEN_OTHER_PATIENT)))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("RES-001"));
        mockMvc.perform(get("/appointments/{id}/attendance-report", appointment.getId()))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("AUTH-002"));

        // An in-person visit has no video report.
        AvailabilitySlot clinicSlot = new AvailabilitySlot(doctor, START.plusSeconds(172800),
                END.plusSeconds(172800), SlotSessionType.IN_PERSON);
        clinicSlot.setLocationAddress("E2E Clinic");
        clinicSlot.setOpen(false);
        slotRepository.save(clinicSlot);
        Appointment clinicVisit = new Appointment(patient, doctor, clinicSlot,
                clinicSlot.getStartAt(), clinicSlot.getEndAt(), ConsultationType.IN_PERSON);
        clinicVisit.setStatus(AppointmentStatus.CONFIRMED);
        appointmentRepository.save(clinicVisit);

        mockMvc.perform(get("/appointments/{id}/attendance-report", clinicVisit.getId())
                        .with(bearer(TOKEN_PATIENT)))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value("BIZ-010"));
    }

    // ---------------------------------------------------------------------------------------------
    // lifecycle
    // ---------------------------------------------------------------------------------------------

    @Test
    @DisplayName("a cancelled visit releases its room and its old events change no other visit")
    void cancellationReleasesTheRoom() throws Exception {
        Appointment second = secondVisit(otherRoom, START.plusSeconds(86400));

        mockMvc.perform(patch("/appointments/{id}/cancel", appointment.getId())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"پیش‌آمد\"}")
                        .with(bearer(TOKEN_PATIENT)).with(csrf()))
                .andExpect(status().isOk());

        assertEquals(AppointmentStatus.CANCELLED,
                appointmentRepository.findById(appointment.getId()).orElseThrow().getStatus());
        assertNotEquals(meetingUrlGenerator.url(room),
                slotRepository.findById(slot.getId()).orElseThrow().getMeetingUrl(),
                "a cancelled visit rotates its room");

        deliverAndExpectAccepted("e2e-cancel-room",
                roomEvent("e2e-cancel-room", "ROOM_CREATED", room, at(1)));
        deliverAndExpectAccepted("e2e-cancel-join",
                participantEvent("e2e-cancel-join", "PARTICIPANT_JOINED", room, at(2),
                        String.valueOf(doctorUser.getId()), "doc-pid-1", "doc-1@8x8.vc"));
        scheduler.processPendingEvents();

        assertEquals(JaasWebhookEventStatus.IGNORED, eventOf("e2e-cancel-room").getStatus());
        assertEquals(JaasWebhookEventStatus.IGNORED, eventOf("e2e-cancel-join").getStatus());
        assertEquals(0, connectionRepository.count());

        String cancelledReport = report(appointment.getId(), TOKEN_PATIENT);
        assertEquals(0, number(cancelledReport, "$.webhookProcessing.ignoredCount"),
                "an event of the released room is not attributed to the cancelled visit");
        String secondReport = report(second.getId(), TOKEN_PATIENT);
        assertEquals(0, number(secondReport, "$.webhookProcessing.processedCount"));
        assertNotNull(second);
    }

    @Test
    @DisplayName("a rescheduled visit rotates the room, binds the new one and keeps the old history")
    void reschedulingRotatesTheRoomAndKeepsHistory() throws Exception {
        // A finished visit of the old room.
        deliverAndExpectAccepted("e2e-before-doc-join",
                participantEvent("e2e-before-doc-join", "PARTICIPANT_JOINED", room, at(2),
                        String.valueOf(doctorUser.getId()), "doc-pid-1", "doc-1@8x8.vc"));
        deliverAndExpectAccepted("e2e-before-doc-left",
                participantEvent("e2e-before-doc-left", "PARTICIPANT_LEFT", room, at(25),
                        String.valueOf(doctorUser.getId()), "doc-pid-1", "doc-1@8x8.vc"));
        scheduler.processPendingEvents();
        assertEquals(1380, number(report(appointment.getId(), TOKEN_DOCTOR),
                "$.participants[0].attendedDurationSeconds"));

        AvailabilitySlot target = new AvailabilitySlot(doctor, START.plusSeconds(86400),
                END.plusSeconds(86400), SlotSessionType.VIRTUAL);
        target.setMeetingUrl(meetingUrlGenerator.generate());
        target.setOpen(true);
        slotRepository.save(target);

        String response = mockMvc.perform(patch("/appointments/{id}/reschedule", appointment.getId())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"slotId\":" + target.getId() + "}")
                        .with(bearer(TOKEN_PATIENT)).with(csrf()))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        long replacementId = ((Number) json(response, "$.id")).longValue();
        VirtualSession replacementSession = sessionRepository
                .findByAppointmentId(replacementId).orElseThrow();
        String newRoom = meetingUrlGenerator.roomOf(
                slotRepository.findById(target.getId()).orElseThrow().getMeetingUrl());
        assertNotNull(newRoom);
        assertNotEquals(room, newRoom, "a reschedule rotates the room");

        // An event of the previous room binds nothing and writes no connection.
        deliverAndExpectAccepted("e2e-old-room",
                roomEvent("e2e-old-room", "ROOM_CREATED", room, at(1)));
        scheduler.processPendingEvents();
        assertEquals(JaasWebhookEventStatus.IGNORED, eventOf("e2e-old-room").getStatus());
        assertNull(eventOf("e2e-old-room").getVirtualSessionId());

        // An event of the new room binds the replacement session.
        deliverAndExpectAccepted("e2e-new-room",
                roomEvent("e2e-new-room", "ROOM_CREATED", newRoom, at(1)));
        scheduler.processPendingEvents();
        assertEquals(JaasWebhookEventStatus.PROCESSED, eventOf("e2e-new-room").getStatus());
        assertEquals(replacementSession.getId(), eventOf("e2e-new-room").getVirtualSessionId());

        // The historical attendance of the old appointment is untouched.
        String oldReport = report(appointment.getId(), TOKEN_DOCTOR);
        assertEquals(1380, number(oldReport, "$.participants[0].attendedDurationSeconds"),
                "the historical attendance of the old visit is untouched");
    }

    // ---------------------------------------------------------------------------------------------
    // schema
    // ---------------------------------------------------------------------------------------------

    @Test
    @DisplayName("Flyway installed V18 to V24 (JaaS part V19 to V24), Hibernate validated the schema and the V24 indexes exist")
    void migrationsAndIndexesAreInstalled() {
        List<String> versions = jdbcTemplate.queryForList(
                "select version from flyway_schema_history order by installed_rank", String.class);
        assertTrue(versions.containsAll(List.of("18", "19", "20", "21", "22", "23", "24")),
                "versions found: " + versions);
        List<Boolean> successes = jdbcTemplate.queryForList(
                "select success from flyway_schema_history order by installed_rank", Boolean.class);
        assertTrue(successes.stream().allMatch(Boolean::booleanValue));

        List<String> indexes = jdbcTemplate.queryForList("""
                select indexname from pg_indexes
                 where schemaname = current_schema()
                   and indexname in ('ix_slots_meeting_url', 'ix_jaas_events_unbound_room')
                """, String.class);
        assertEquals(List.of("ix_jaas_events_unbound_room", "ix_slots_meeting_url"),
                indexes.stream().sorted().toList());
    }

    // ---------------------------------------------------------------------------------------------
    // helpers
    // ---------------------------------------------------------------------------------------------

    /** One visit of this doctor, on its own slot and room. */
    private Appointment secondVisit(String room, Instant startAt) {
        AvailabilitySlot secondSlot = new AvailabilitySlot(doctor, startAt,
                startAt.plusSeconds(1800), SlotSessionType.VIRTUAL);
        secondSlot.setMeetingUrl(meetingUrlGenerator.url(room));
        secondSlot.setOpen(false);
        slotRepository.save(secondSlot);
        Appointment second = new Appointment(patient, doctor, secondSlot, startAt,
                startAt.plusSeconds(1800), ConsultationType.VIRTUAL);
        second.setStatus(AppointmentStatus.CONFIRMED);
        appointmentRepository.save(second);
        sessionService.openIfVirtual(second);
        return second;
    }

    private Map<String, Object> roomEvent(String key, String type, String room, Instant at) {
        return envelope(key, type, APP_ID, APP_ID + "/" + room, at, Map.of());
    }

    private Map<String, Object> roomEventForApp(String key, String type, String appId,
                                                String room, Instant at) {
        return envelope(key, type, appId, appId + "/" + room, at, Map.of());
    }

    private Map<String, Object> participantEvent(String key, String type, String room, Instant at,
                                                 String jaasUserId, String participantId,
                                                 String participantJid) {
        return envelope(key, type, APP_ID, APP_ID + "/" + room, at,
                participantData(jaasUserId, participantId, participantJid));
    }

    private Map<String, Object> participantData(String jaasUserId, String participantId,
                                                String participantJid) {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("id", jaasUserId);
        data.put("name", "E2E Participant");
        data.put("participantId", participantId);
        data.put("participantJid", participantJid);
        return data;
    }

    private Map<String, Object> envelope(String key, String eventType, String appId, String fqn,
                                         Instant at, Map<String, Object> data) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("idempotencyKey", key);
        payload.put("customerId", "e2e-customer");
        payload.put("appId", appId);
        payload.put("eventType", eventType);
        payload.put("sessionId", MEETING_SESSION);
        payload.put("timestamp", at.toEpochMilli());
        payload.put("fqn", fqn);
        payload.put("data", data);
        return payload;
    }

    /** {@code t=<seconds>,v1=<base64 HMAC-SHA256 over t + "." + body>}. */
    private static String signature(String body, long timestamp) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(SECRET.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            byte[] digest = mac.doFinal((timestamp + "." + body).getBytes(StandardCharsets.UTF_8));
            return "t=" + timestamp + ",v1=" + Base64.getEncoder().encodeToString(digest);
        } catch (Exception exception) {
            throw new IllegalStateException(exception);
        }
    }

    private String deliverAndExpectAccepted(String key, Map<String, Object> payload)
            throws Exception {
        String body = objectMapper.writeValueAsString(payload);
        mockMvc.perform(post("/webhooks/jaas")
                        .contentType(MediaType.APPLICATION_JSON)
                        .characterEncoding(StandardCharsets.UTF_8)
                        .content(body)
                        .header(JaasSignatureVerifier.SIGNATURE_HEADER,
                                signature(body, now.getEpochSecond())))
                .andExpect(status().isOk());
        return key;
    }

    private void claimAndProcess(Long eventId) {
        String token = claimService.claim(eventId).orElseThrow();
        processor.process(eventId, token);
    }

    private JaasWebhookEvent eventOf(String key) {
        return eventRepository.findByIdempotencyKey(key).orElseThrow();
    }

    private String sessionBody(Long appointmentId, String token) throws Exception {
        return mockMvc.perform(get("/appointments/{id}/session", appointmentId)
                        .with(bearer(token)))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
    }

    private String report(Long appointmentId, String token) throws Exception {
        return mockMvc.perform(get("/appointments/{id}/attendance-report", appointmentId)
                        .with(bearer(token)))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
    }

    private static Object json(String body, String path) {
        return com.jayway.jsonpath.JsonPath.read(body, path);
    }

    private static long number(String body, String path) {
        return ((Number) json(body, path)).longValue();
    }

    private static double decimal(String body, String path) {
        return ((Number) json(body, path)).doubleValue();
    }

    /** Verifies the RS256 signature and the documented shape of one JaaS token. */
    @SuppressWarnings("unchecked")
    private void assertJaasToken(String token, Long userId, String room, boolean moderator)
            throws Exception {
        String[] parts = token.split("\\.");
        assertEquals(3, parts.length);

        Map<String, Object> header = objectMapper.readValue(
                Base64.getUrlDecoder().decode(parts[0]), Map.class);
        Map<String, Object> claims = objectMapper.readValue(
                Base64.getUrlDecoder().decode(parts[1]), Map.class);

        assertEquals("RS256", header.get("alg"));
        assertEquals(APP_ID + "/4f4910", header.get("kid"));
        assertEquals("jitsi", claims.get("aud"));
        assertEquals("chat", claims.get("iss"));
        assertEquals(APP_ID, claims.get("sub"));
        assertEquals(room, claims.get("room"));
        assertNotEquals("*", claims.get("room"));
        assertEquals(APP_ID, properties.getAppId());

        Map<String, Object> context = (Map<String, Object>) claims.get("context");
        Map<String, Object> user = (Map<String, Object>) context.get("user");
        assertEquals(String.valueOf(userId), user.get("id"));
        if (moderator) {
            assertEquals("true", user.get("moderator"));
        } else {
            assertFalse(user.containsKey("moderator"), "only the doctor is a moderator");
        }

        long exp = ((Number) claims.get("exp")).longValue();
        assertTrue(exp <= END.plusSeconds(600).getEpochSecond(),
                "a token never lives far past the visit");
        assertTrue(exp > NOW.getEpochSecond());

        String signingInput = parts[0] + "." + parts[1];
        Signature verifier = Signature.getInstance("SHA256withRSA");
        verifier.initVerify(TestJaasKeys.keyPair().getPublic());
        verifier.update(signingInput.getBytes(StandardCharsets.US_ASCII));
        assertTrue(verifier.verify(Base64.getUrlDecoder().decode(parts[2])),
                "the token is signed by the test key");

        Signature foreign = Signature.getInstance("SHA256withRSA");
        foreign.initVerify(foreignKeyPair().getPublic());
        foreign.update(signingInput.getBytes(StandardCharsets.US_ASCII));
        assertFalse(foreign.verify(Base64.getUrlDecoder().decode(parts[2])),
                "no other key verifies the token");
    }

    private static KeyPair foreignKeyPair() {
        try {
            KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
            generator.initialize(2048);
            return generator.generateKeyPair();
        } catch (Exception exception) {
            throw new IllegalStateException(exception);
        }
    }

    private void stubToken(String token, Long userId, RoleName role) {
        lenient().when(accessTokenIssuer.verify(eq(token), any())).thenReturn(Optional.of(
                new JwtAccessTokenIssuer.TokenClaims(userId, role, now.plusSeconds(900))));
    }

    private static RequestPostProcessor bearer(String token) {
        return request -> {
            request.addHeader("Authorization", "Bearer " + token);
            return request;
        };
    }

    private static RequestPostProcessor csrf() {
        return request -> {
            request.addHeader("X-XSRF-TOKEN", CSRF_TOKEN);
            request.setCookies(new Cookie("XSRF-TOKEN", CSRF_TOKEN));
            return request;
        };
    }

    private Instant at(int minuteOfVisit) {
        return START.plus(minuteOfVisit, ChronoUnit.MINUTES);
    }

    private void ensureZeroCommissionPolicy() {
        var admins = jdbcTemplate.queryForList(
                "select id from users where role_id = (select id from roles where name='ADMIN') limit 1",
                Long.class);
        long adminId = admins.isEmpty() ? createAdmin() : admins.get(0);
        Integer activeZero = jdbcTemplate.queryForObject(
                "select count(*) from commission_policies where active = true and rate = 0.00",
                Integer.class);
        if (activeZero != null && activeZero > 0) {
            return;
        }
        jdbcTemplate.update("update commission_policies set active = false where active = true");
        Long version = jdbcTemplate.queryForObject(
                "select coalesce(max(version), 0) + 1 from commission_policies", Long.class);
        jdbcTemplate.update(
                "insert into commission_policies(version, rate, active, created_by) "
                        + "values (?, 0.00, true, ?)",
                version, adminId);
    }

    private long createAdmin() {
        String suffix = UUID.randomUUID().toString().replace("-", "");
        String nationalId = String.format("%010d",
                Math.floorMod(UUID.randomUUID().getMostSignificantBits(), 9_000_000_000L)
                        + 1_000_000_000L);
        return jdbcTemplate.queryForObject(
                "insert into users(email, password_hash, full_name, national_id, role_id) "
                        + "values (?, 'test-hash', 'E2E Admin', ?, "
                        + "(select id from roles where name='ADMIN')) returning id",
                Long.class, "e2e-admin-" + suffix + "@example.test", nationalId);
    }

    private User user(String email, String nationalId, String fullName, Role role) {
        User user = new User(email, "$2a$10$e2e.integration.hash", fullName, nationalId, role);
        user.setPhone("09120000000");
        user.setPasswordChangedAt(NOW);
        return userRepository.save(user);
    }


    private static String envOrDefault(String name, String fallback) {
        String value = System.getenv(name);
        return value == null ? fallback : value;
    }

}
