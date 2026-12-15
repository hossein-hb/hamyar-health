package ir.ArkByte.hamyar.video;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicLong;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import ir.ArkByte.hamyar.appointment.domain.Appointment;
import ir.ArkByte.hamyar.appointment.domain.AppointmentStatus;
import ir.ArkByte.hamyar.appointment.domain.ConsultationType;
import ir.ArkByte.hamyar.appointment.domain.VirtualSession;
import ir.ArkByte.hamyar.appointment.domain.VirtualSessionStatus;
import ir.ArkByte.hamyar.appointment.repository.AppointmentRepository;
import ir.ArkByte.hamyar.appointment.repository.VirtualSessionRepository;
import ir.ArkByte.hamyar.doctor.domain.AvailabilitySlot;
import ir.ArkByte.hamyar.doctor.domain.Doctor;
import ir.ArkByte.hamyar.doctor.domain.DoctorVerificationStatus;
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
import ir.ArkByte.hamyar.video.service.JaasParticipantEdge;
import ir.ArkByte.hamyar.video.service.JaasParticipantIdentityResolver;
import ir.ArkByte.hamyar.video.service.JaasRoomBindingHandler;
import ir.ArkByte.hamyar.video.service.JaasRoomBindingResolver;
import ir.ArkByte.hamyar.video.service.JaasWebhookClaimService;
import ir.ArkByte.hamyar.video.service.JaasWebhookEventProcessor;
import ir.ArkByte.hamyar.video.service.JaasWebhookHandler;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;

/**
 * Transaction consistency of one webhook attempt on a real PostgreSQL (P2-10).
 *
 * <p>The H2 tests already describe the lifecycle. This class checks the same promises on the engine
 * of the deployment, where the row lock, the rollback and the conditional updates really are what
 * keeps two workers apart:</p>
 *
 * <ul>
 *   <li>the participant connection and the {@code PROCESSED} status commit together;</li>
 *   <li>a handler that throws leaves neither the connection nor a processed status behind;</li>
 *   <li>another transaction cannot see the connection while the attempt is still open;</li>
 *   <li>a worker whose claim was recovered cannot write anything;</li>
 *   <li>two workers that claim one row: exactly one wins.</li>
 * </ul>
 *
 * <p>The class runs without a wrapping test transaction, because the processor and the claim service
 * open their own. Each test deletes only its own fixtures after execution, preserving immutable
 * commission-policy history and audit actor references.</p>
 */
@DataJpaTest(properties = {
        "spring.flyway.enabled=true",
        "spring.jpa.hibernate.ddl-auto=validate"
})
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@EnableConfigurationProperties(JaasProperties.class)
@Import({JaasWebhookEventProcessor.class, JaasWebhookClaimService.class,
        JaasRoomBindingHandler.class, JaasRoomBindingResolver.class,
        JaasParticipantConnectionHandler.class, JaasParticipantConnectionService.class,
        JaasParticipantIdentityResolver.class, MeetingUrlGenerator.class,
        JaasWebhookPostgresTransactionTest.TestConfig.class})
@Transactional(propagation = Propagation.NOT_SUPPORTED)
@EnabledIfEnvironmentVariable(named = "HAMYAR_PG_TEST_URL", matches = "jdbc:postgresql:.*")
class JaasWebhookPostgresTransactionTest {

    private static final AtomicLong FIXTURE_SEQUENCE = new AtomicLong();

    private static final Instant NOW = Instant.parse("2026-12-11T10:00:00Z");
    private static final String APP_ID = "vpaas-magic-cookie-1fc542a3e4414a44b2611668195e2bfe";

    private static final String MEETING_SESSION = "bcf942bf-e274-4a2b-bd7d-b34c44106add";
    private static final String PARTICIPANT_ID = "c97cc007";
    private static final String PARTICIPANT_JID = "c97cc007-f4ed-4102-b84e-d2a6ff42e6c7@8x8.vc";
    private static final String PROBE_EVENT_TYPE = "PROBE_PARTICIPANT_JOINED";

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
    @Autowired private ProbeHandler probe;
    @Autowired private JdbcTemplate jdbcTemplate;

    private User patient;
    private User doctorUser;
    private Doctor doctor;
    private Long sessionId;
    private String fixtureKey;
    private String room;
    private String otherRoom;
    private int counter;

    @TestConfiguration(proxyBeanMethods = false)
    static class TestConfig {

        @Bean
        Clock webhookPostgresClock() {
            return Clock.fixed(NOW, ZoneOffset.UTC);
        }

        @Bean
        ObjectMapper webhookPostgresObjectMapper() {
            return JsonMapper.builder().build();
        }

        @Bean
        ProbeHandler probeHandler(JaasRoomBindingResolver bindingResolver,
                                  JaasParticipantConnectionService connectionService) {
            return new ProbeHandler(bindingResolver, connectionService);
        }
    }

    @DynamicPropertySource
    static void postgresProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", () -> System.getenv("HAMYAR_PG_TEST_URL"));
        registry.add("spring.datasource.username",
                () -> envOrDefault("HAMYAR_PG_TEST_USERNAME", "postgres"));
        registry.add("spring.datasource.password",
                () -> envOrDefault("HAMYAR_PG_TEST_PASSWORD", ""));
        registry.add("spring.datasource.driver-class-name", () -> "org.postgresql.Driver");
    }

    @AfterEach
    void cleanWebhookFixtures() {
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
        jdbcTemplate.update("delete from jaas_webhook_events where idempotency_key like ? "
                + "or virtual_session_id in (" + sessionIds + ")", "key-pg-tx-" + fixtureKey + "%",
                doctorId);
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

    @BeforeEach
    void seedOneVisit() {
        counter = 0;
        long fixtureNumber = FIXTURE_SEQUENCE.incrementAndGet();
        fixtureKey = fixtureNumber + "-" + UUID.randomUUID();
        room = meetingUrlGenerator.newRoom();
        otherRoom = meetingUrlGenerator.newRoom();
        probe.reset();

        properties.setAppId(APP_ID);

        Role patientRole = roleRepository.findByName(RoleName.PATIENT).orElseThrow();
        Role doctorRole = roleRepository.findByName(RoleName.DOCTOR).orElseThrow();
        long nationalIdBase = 8_100_000_000L
                + Math.floorMod(UUID.randomUUID().getMostSignificantBits(), 100_000_000L) * 10;
        patient = user("pg-tx-patient-" + fixtureKey + "@example.com",
                Long.toString(nationalIdBase + 1), "بیمار تست", patientRole);
        doctorUser = user("pg-tx-doctor-" + fixtureKey + "@example.com",
                Long.toString(nationalIdBase + 2), "دکتر تست", doctorRole);

        Specialty specialty = specialtyRepository.save(new Specialty("Probe Transactions " + fixtureKey));
        doctor = new Doctor(doctorUser, specialty, "PG-TX-" + fixtureKey);
        doctor.setVerificationStatus(DoctorVerificationStatus.VERIFIED);
        doctor.setVerifiedAt(NOW);
        doctorRepository.save(doctor);

        Instant startAt = NOW.plusSeconds(3600);
        AvailabilitySlot slot = new AvailabilitySlot(doctor, startAt, startAt.plusSeconds(1800),
                SlotSessionType.VIRTUAL);
        slot.setMeetingUrl(meetingUrlGenerator.url(room));
        slot.setOpen(false);
        slotRepository.save(slot);

        Appointment appointment = new Appointment(patient, doctor, slot, slot.getStartAt(),
                slot.getEndAt(), ConsultationType.VIRTUAL);
        appointment.setStatus(AppointmentStatus.CONFIRMED);
        appointmentRepository.save(appointment);

        VirtualSession session = new VirtualSession(appointment);
        session.setStatus(VirtualSessionStatus.SCHEDULED);
        sessionId = virtualSessionRepository.save(session).getId();

        probe.jaasUserId = String.valueOf(patient.getId());
    }

    @Test
    @DisplayName("a JOIN commits the connection and the PROCESSED status together")
    void joinAndStatusCommitTogether() {
        JaasWebhookEvent join = storedJoin("PARTICIPANT_JOINED", 1_000L, room, String.valueOf(
                patient.getId()));

        process(join);

        assertEquals(JaasWebhookEventStatus.PROCESSED, statusOf(join.getId()));
        assertEquals(sessionId, eventRepository.findById(join.getId()).orElseThrow()
                .getVirtualSessionId());
        assertEquals(1, connectionCount(), "the connection must be committed with the status");
        JaasParticipantConnection connection = connectionRepository
                .findByVirtualSessionIdOrderByJoinedAtAsc(sessionId).getFirst();
        assertEquals(Instant.ofEpochMilli(1_000L), connection.getJoinedAt());
        assertEquals(patient.getId(), connection.getParticipantUserId());
        assertEquals(RoleName.PATIENT, connection.getParticipantRole());
    }

    @Test
    @DisplayName("a connection of the probe is invisible and the event is PROCESSING until commit")
    void connectionIsInvisibleUntilTheAttemptCommits() throws Exception {
        JaasWebhookEvent event = storedProbe(5_000L, room);
        String token = claimService.claim(event.getId()).orElseThrow();
        probe.holdTheAttempt();

        ExecutorService executor = Executors.newSingleThreadExecutor();
        try {
            Future<?> attempt = executor.submit(() -> processor.process(event.getId(), token));
            assertTrue(probe.awaitApplied(10), "the handler must reach the database");

            assertEquals("PROCESSING", rawStatusOf(event.getId()));
            assertEquals(0, connectionCount(),
                    "an uncommitted connection must not be visible to another transaction");

            probe.releaseTheAttempt();
            attempt.get(20, TimeUnit.SECONDS);
        } finally {
            executor.shutdownNow();
        }

        assertEquals("PROCESSED", rawStatusOf(event.getId()));
        assertEquals(1, connectionCount(), "the committed attempt shows both results");
    }

    @Test
    @DisplayName("a failing handler rolls the connection back and leaves the event PROCESSING")
    void failedHandlerRollsBackTheConnection() {
        JaasWebhookEvent event = storedProbe(6_000L, room);
        String token = claimService.claim(event.getId()).orElseThrow();
        probe.failAfterRecord = true;

        assertThrows(IllegalStateException.class,
                () -> processor.process(event.getId(), token));

        assertEquals(JaasWebhookEventStatus.PROCESSING, statusOf(event.getId()));
        assertNull(eventRepository.findById(event.getId()).orElseThrow().getProcessedAt());
        assertEquals(0, connectionCount(), "a rolled-back connection must not survive");
    }

    @Test
    @DisplayName("a failed attempt is retried and the second attempt commits both results")
    void failedAttemptCanBeRetried() {
        JaasWebhookEvent event = storedProbe(7_000L, room);
        String token = claimService.claim(event.getId()).orElseThrow();
        probe.failAfterRecord = true;
        assertThrows(IllegalStateException.class,
                () -> processor.process(event.getId(), token));

        claimService.recordFailure(event.getId(), token);
        JaasWebhookEvent rescheduled = eventRepository.findById(event.getId()).orElseThrow();
        assertEquals(JaasWebhookEventStatus.PENDING, rescheduled.getStatus());
        assertEquals(1, rescheduled.getAttempts());
        assertNotNull(rescheduled.getNextAttemptAt());
        assertEquals(0, connectionCount());

        // The back-off has passed, so the queue releases the event for its second attempt.
        jdbcTemplate.update("update jaas_webhook_events set next_attempt_at = ? where id = ?",
                Timestamp.from(NOW.minusSeconds(60)), event.getId());
        probe.failAfterRecord = false;

        process(event);

        assertEquals(JaasWebhookEventStatus.PROCESSED, statusOf(event.getId()));
        assertEquals(2, eventRepository.findById(event.getId()).orElseThrow().getAttempts());
        assertEquals(1, connectionCount());
    }

    @Test
    @DisplayName("a worker whose claim was recovered cannot change the event or write a connection")
    void staleClaimTokenCannotFinishTheEvent() {
        JaasWebhookEvent event = storedProbe(8_000L, room);
        String staleToken = claimService.claim(event.getId()).orElseThrow();
        jdbcTemplate.update("update jaas_webhook_events set claimed_at = ? where id = ?",
                Timestamp.from(NOW.minusSeconds(3600)), event.getId());

        assertEquals(1, claimService.recoverAbandoned(), "the lease must expire the claim");
        assertEquals(JaasWebhookEventStatus.PENDING, statusOf(event.getId()));
        String currentToken = claimService.claim(event.getId()).orElseThrow();

        processor.process(event.getId(), staleToken);

        assertEquals(JaasWebhookEventStatus.PROCESSING, statusOf(event.getId()));
        assertEquals(0, connectionCount(), "the stale worker must write nothing");

        processor.process(event.getId(), currentToken);

        assertEquals(JaasWebhookEventStatus.PROCESSED, statusOf(event.getId()));
        assertEquals(1, connectionCount());
    }

    @Test
    @DisplayName("two workers that claim one row on PostgreSQL: exactly one wins")
    void twoWorkersClaimOneRow() throws Exception {
        JaasWebhookEvent event = storedProbe(9_000L, room);

        CountDownLatch start = new CountDownLatch(1);
        ExecutorService executor = Executors.newFixedThreadPool(2);
        try {
            Callable<Optional<String>> attempt = () -> {
                start.await(5, TimeUnit.SECONDS);
                return claimService.claim(event.getId());
            };
            List<Future<Optional<String>>> results =
                    List.of(executor.submit(attempt), executor.submit(attempt));
            start.countDown();

            int winners = 0;
            for (Future<Optional<String>> result : results) {
                if (result.get(20, TimeUnit.SECONDS).isPresent()) {
                    winners++;
                }
            }

            assertEquals(1, winners, "the conditional update must let one worker own the row");
        } finally {
            executor.shutdownNow();
        }

        JaasWebhookEvent stored = eventRepository.findById(event.getId()).orElseThrow();
        assertEquals(JaasWebhookEventStatus.PROCESSING, stored.getStatus());
        assertEquals(1, stored.getAttempts());
        assertEquals(0, connectionCount());
    }

    @Test
    @DisplayName("an event of another room writes no connection and stays out of this visit")
    void anotherRoomWritesNoConnection() {
        JaasWebhookEvent event = storedProbe(10_000L, otherRoom);

        process(event);

        assertEquals(JaasWebhookEventStatus.IGNORED, statusOf(event.getId()));
        assertNull(eventRepository.findById(event.getId()).orElseThrow().getVirtualSessionId());
        assertEquals(0, connectionCount());
    }

    // ---------------------------------------------------------------------------------------------
    // helpers
    // ---------------------------------------------------------------------------------------------


    private void process(JaasWebhookEvent event) {
        String token = claimService.claim(event.getId()).orElseThrow();
        processor.process(event.getId(), token);
    }

    private JaasWebhookEventStatus statusOf(Long id) {
        return eventRepository.findById(id).orElseThrow().getStatus();
    }

    private String rawStatusOf(Long id) {
        return jdbcTemplate.queryForObject("select status from jaas_webhook_events where id = ?",
                String.class, id);
    }

    private int connectionCount() {
        Integer count = jdbcTemplate.queryForObject(
                "select count(*) from jaas_participant_connections where virtual_session_id = ?",
                Integer.class, sessionId);
        return count == null ? 0 : count;
    }

    private JaasWebhookEvent storedProbe(long eventTs, String room) {
        counter++;
        JaasWebhookEvent event = new JaasWebhookEvent("key-pg-tx-" + fixtureKey + "-probe-" + counter,
                PROBE_EVENT_TYPE, eventTs, "{}");
        event.setAppId(APP_ID);
        event.setRoomName(room);
        event.setFqn(APP_ID + "/" + room);
        event.setSessionId(MEETING_SESSION);
        return eventRepository.saveAndFlush(event);
    }

    /** A participant event with the documented payload, exactly as intake stores it. */
    private JaasWebhookEvent storedJoin(String eventType, long eventTs, String room,
                                        String jaasUserId) {
        counter++;
        String body = "{\"eventType\":\"" + eventType + "\",\"sessionId\":\"" + MEETING_SESSION
                + "\",\"data\":{\"id\":\"" + jaasUserId + "\",\"name\":\"Test User\","
                + "\"participantId\":\"" + PARTICIPANT_ID + "\",\"participantJid\":\""
                + PARTICIPANT_JID + "\"}}";
        JaasWebhookEvent event = new JaasWebhookEvent("key-pg-tx-" + fixtureKey + "-real-" + counter,
                eventType, eventTs, body);
        event.setAppId(APP_ID);
        event.setRoomName(room);
        event.setFqn(APP_ID + "/" + room);
        event.setSessionId(MEETING_SESSION);
        return eventRepository.saveAndFlush(event);
    }

    private User user(String email, String nationalId, String fullName, Role role) {
        User user = new User(email, "$2a$10$pg.integration.hash", fullName, nationalId, role);
        user.setPhone("09120000000");
        user.setPasswordChangedAt(NOW);
        return userRepository.save(user);
    }

    private static String envOrDefault(String name, String fallback) {
        String value = System.getenv(name);
        return value == null ? fallback : value;
    }

    /**
     * A stand-in for a handler that needs a real row and a real transaction.
     *
     * <p>It records one connection through the published P2-04 service, can hold its transaction
     * open until the test looks, and can fail after the write. It answers one event type that no
     * production handler owns, so the two never compete.</p>
     */
    static class ProbeHandler implements JaasWebhookHandler {

        private final JaasRoomBindingResolver bindingResolver;
        private final JaasParticipantConnectionService connectionService;

        private volatile String jaasUserId;
        private volatile boolean failAfterRecord;
        private volatile CountDownLatch applied;
        private volatile CountDownLatch release;

        ProbeHandler(JaasRoomBindingResolver bindingResolver,
                     JaasParticipantConnectionService connectionService) {
            this.bindingResolver = bindingResolver;
            this.connectionService = connectionService;
        }

        @Override
        public boolean supports(String eventType) {
            return PROBE_EVENT_TYPE.equals(eventType);
        }

        @Override
        public JaasWebhookEventStatus handle(JaasWebhookEvent event) {
            Long virtualSessionId = bindingResolver.resolveSessionId(event);
            if (virtualSessionId == null) {
                return JaasWebhookEventStatus.IGNORED;
            }
            event.setVirtualSessionId(virtualSessionId);
            boolean recorded = connectionService.record(virtualSessionId, new JaasParticipantEdge(
                    event.getSessionId(), PARTICIPANT_ID, PARTICIPANT_JID, jaasUserId, null, true,
                    event.getEventTs()));
            CountDownLatch reached = applied;
            if (reached != null) {
                reached.countDown();
            }
            CountDownLatch gate = release;
            if (gate != null) {
                try {
                    if (!gate.await(20, TimeUnit.SECONDS)) {
                        throw new IllegalStateException("the test did not release the attempt");
                    }
                } catch (InterruptedException exception) {
                    Thread.currentThread().interrupt();
                    throw new IllegalStateException("the attempt was interrupted", exception);
                }
            }
            if (failAfterRecord) {
                throw new IllegalStateException("processing failed on purpose");
            }
            return recorded ? JaasWebhookEventStatus.PROCESSED : JaasWebhookEventStatus.IGNORED;
        }

        void holdTheAttempt() {
            applied = new CountDownLatch(1);
            release = new CountDownLatch(1);
        }

        boolean awaitApplied(long seconds) {
            CountDownLatch reached = applied;
            try {
                return reached != null && reached.await(seconds, TimeUnit.SECONDS);
            } catch (InterruptedException exception) {
                Thread.currentThread().interrupt();
                return false;
            }
        }

        void releaseTheAttempt() {
            CountDownLatch gate = release;
            if (gate != null) {
                gate.countDown();
            }
        }

        void reset() {
            jaasUserId = null;
            failAfterRecord = false;
            applied = null;
            release = null;
        }
    }
}
