package ir.ArkByte.hamyar.video;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.function.Supplier;

import org.hibernate.SessionFactory;
import org.hibernate.stat.Statistics;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import ir.ArkByte.hamyar.appointment.api.dto.AttendanceParticipantResponse;
import ir.ArkByte.hamyar.appointment.api.dto.AttendanceReportResponse;
import ir.ArkByte.hamyar.appointment.domain.Appointment;
import ir.ArkByte.hamyar.appointment.domain.AppointmentStatus;
import ir.ArkByte.hamyar.appointment.domain.AttendanceReportStatus;
import ir.ArkByte.hamyar.appointment.domain.ConsultationType;
import ir.ArkByte.hamyar.appointment.domain.VirtualSession;
import ir.ArkByte.hamyar.appointment.domain.VirtualSessionStatus;
import ir.ArkByte.hamyar.appointment.repository.AppointmentRepository;
import ir.ArkByte.hamyar.appointment.repository.VirtualSessionRepository;
import ir.ArkByte.hamyar.appointment.service.AttendanceReportService;
import ir.ArkByte.hamyar.common.exception.BusinessRuleViolationException;
import ir.ArkByte.hamyar.common.exception.ResourceNotFoundException;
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
import ir.ArkByte.hamyar.video.service.JaasAttendanceService;
import ir.ArkByte.hamyar.video.service.JaasRoomBindingResolver;
import ir.ArkByte.hamyar.video.service.JaasWebhookProcessingState;
import ir.ArkByte.hamyar.video.service.JaasWebhookProcessingStateService;
import jakarta.persistence.EntityManager;
import jakarta.persistence.EntityManagerFactory;

/**
 * The attendance report and the webhook state behind it (P2-08, P2-09), on a real PostgreSQL.
 *
 * <p>Every H2 test of these tasks builds its schema from the entities. This class does the opposite:
 * Flyway applies V1 to V24 exactly as a deployment does, Hibernate only validates the result, and
 * the report queries run on the engine they run on in production. It covers what H2 cannot prove:
 * the migrations themselves, the SQL of the two grouped counts, the enum and numeric mapping of
 * their rows, the partial indexes of the read path, and the access rule of the report.</p>
 *
 * <p>The class runs only when {@code HAMYAR_PG_TEST_URL} names a PostgreSQL database, like the
 * existing nearby-doctors integration test. The database must be a disposable one: every test runs
 * in a transaction that rolls back, but Flyway keeps its schema in place.</p>
 */
@DataJpaTest(properties = {
        "spring.flyway.enabled=true",
        "spring.jpa.hibernate.ddl-auto=validate",
        "spring.jpa.properties.hibernate.generate_statistics=true"
})
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@EnableConfigurationProperties(JaasProperties.class)
@Import({AttendanceReportService.class, JaasAttendanceService.class,
        JaasWebhookProcessingStateService.class, JaasRoomBindingResolver.class,
        MeetingUrlGenerator.class})
@EnabledIfEnvironmentVariable(named = "HAMYAR_PG_TEST_URL", matches = "jdbc:postgresql:.*")
class AttendanceReportPostgresIntegrationTest {

    private static final Instant START = Instant.parse("2026-12-11T10:00:00Z");
    private static final Instant END = START.plusSeconds(2700);      // 45 minutes
    private static final String APP_ID = "vpaas-magic-cookie-1fc542a3e4414a44b2611668195e2bfe";
    private static final String OTHER_APP_ID =
            "vpaas-magic-cookie-0000000000000000000000000000ffff";
    private static final String ROOM = "hamyar-4f4910c3a94b4f6e8d1f0b2c3d4e5f60";
    private static final String OTHER_ROOM = "hamyar-aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa";
    private static final String MEETING_SESSION = "bcf942bf-e274-4a2b-bd7d-b34c44106add";

    @Autowired private AppointmentRepository appointmentRepository;
    @Autowired private VirtualSessionRepository virtualSessionRepository;
    @Autowired private AvailabilitySlotRepository slotRepository;
    @Autowired private DoctorRepository doctorRepository;
    @Autowired private UserRepository userRepository;
    @Autowired private SpecialtyRepository specialtyRepository;
    @Autowired private RoleRepository roleRepository;
    @Autowired private JaasParticipantConnectionRepository connectionRepository;
    @Autowired private JaasWebhookEventRepository eventRepository;
    @Autowired private JaasWebhookProcessingStateService webhookStateService;
    @Autowired private JaasRoomBindingResolver bindingResolver;
    @Autowired private AttendanceReportService service;
    @Autowired private JaasProperties properties;
    @Autowired private MeetingUrlGenerator meetingUrlGenerator;
    @Autowired private JdbcTemplate jdbcTemplate;
    @Autowired private EntityManager entityManager;
    @Autowired private EntityManagerFactory entityManagerFactory;

    private User patient;
    private User doctorUser;
    private Doctor doctor;
    private AvailabilitySlot slot;
    private Appointment appointment;
    private VirtualSession session;
    private int counter;

    @DynamicPropertySource
    static void postgresProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", () -> System.getenv("HAMYAR_PG_TEST_URL"));
        registry.add("spring.datasource.username",
                () -> envOrDefault("HAMYAR_PG_TEST_USERNAME", "postgres"));
        registry.add("spring.datasource.password",
                () -> envOrDefault("HAMYAR_PG_TEST_PASSWORD", ""));
        registry.add("spring.datasource.driver-class-name", () -> "org.postgresql.Driver");
    }

    @BeforeEach
    void seedOneFinishedVisit() {
        counter = 0;
        properties.setAppId(APP_ID);

        Role patientRole = roleRepository.findByName(RoleName.PATIENT).orElseThrow();
        Role doctorRole = roleRepository.findByName(RoleName.DOCTOR).orElseThrow();
        patient = user("pg-report-patient@example.com", "0012345678", "بیمار تست", patientRole);
        doctorUser = user("pg-report-doctor@example.com", "0098765432", "دکتر تست", doctorRole);

        Specialty specialty = specialtyRepository.save(new Specialty("Probe Cardiology " + APP_ID));
        doctor = new Doctor(doctorUser, specialty, "PG-LIC-1");
        doctor.setVerificationStatus(DoctorVerificationStatus.VERIFIED);
        doctor.setVerifiedAt(START);
        doctorRepository.save(doctor);

        slot = new AvailabilitySlot(doctor, START, END, SlotSessionType.VIRTUAL);
        slot.setMeetingUrl(meetingUrlGenerator.url(ROOM));
        slot.setOpen(false);
        slotRepository.save(slot);

        appointment = new Appointment(patient, doctor, slot, START, END, ConsultationType.VIRTUAL);
        appointment.setStatus(AppointmentStatus.CONFIRMED);
        appointmentRepository.save(appointment);

        session = new VirtualSession(appointment);
        session.setStatus(VirtualSessionStatus.COMPLETED);
        session.setStartedAt(START);
        session.setEndedAt(END);
        virtualSessionRepository.save(session);
        entityManager.flush();
    }

    // ---------------------------------------------------------------------------------------------
    // schema
    // ---------------------------------------------------------------------------------------------

    @Test
    @DisplayName("Flyway installs V18 to V24 (JaaS part V19 to V24) and Hibernate validates the resulting schema")
    void flywayInstallsTheVideoMigrations() {
        List<String> versions = jdbcTemplate.queryForList(
                "select version from flyway_schema_history order by installed_rank", String.class);
        List<Boolean> successes = jdbcTemplate.queryForList(
                "select success from flyway_schema_history order by installed_rank", Boolean.class);

        assertTrue(versions.containsAll(
                        List.of("18", "19", "20", "21", "22", "23", "24")),
                "every video migration must be applied: " + versions);
        assertTrue(successes.stream().allMatch(Boolean::booleanValue),
                "a failed migration must never be left behind");
    }

    @Test
    @DisplayName("the video constraints of V20 to V23 exist on PostgreSQL")
    void videoConstraintsExist() {
        List<String> constraints = jdbcTemplate.queryForList("""
                select conname
                  from pg_constraint
                 where conname in ('ck_jaas_events_status', 'ck_jaas_events_processed',
                                   'ck_jaas_events_claim', 'ck_jaas_events_binding',
                                   'fk_jaas_events_virtual_session', 'uq_jaas_connections_identity',
                                   'ck_jaas_connections_edge', 'ck_jaas_connections_identity_pair',
                                   'fk_jaas_connections_user')
                """, String.class);

        assertEquals(9, constraints.size(), "constraints found: " + constraints);
    }

    @Test
    @DisplayName("the two read-path indexes of V24 exist on PostgreSQL")
    void reportIndexesExist() {
        List<String> indexes = jdbcTemplate.queryForList("""
                select indexname
                  from pg_indexes
                 where schemaname = current_schema()
                   and indexname in ('ix_slots_meeting_url', 'ix_jaas_events_unbound_room')
                """, String.class);

        assertEquals(List.of("ix_jaas_events_unbound_room", "ix_slots_meeting_url"),
                indexes.stream().sorted().toList());
    }

    // ---------------------------------------------------------------------------------------------
    // the grouped counts of P2-09 on PostgreSQL
    // ---------------------------------------------------------------------------------------------

    @Test
    @DisplayName("the bound count returns the status enum, the attempts and the row count")
    void boundCountMapsItsColumns() {
        finalEvent(JaasWebhookEventStatus.PROCESSED, 1).setVirtualSessionId(session.getId());
        finalEvent(JaasWebhookEventStatus.PROCESSED, 1).setVirtualSessionId(session.getId());
        finalEvent(JaasWebhookEventStatus.IGNORED, 1).setVirtualSessionId(session.getId());
        entityManager.flush();

        List<Object[]> rows = eventRepository.countBoundByStatus(session.getId());

        assertEquals(2, rows.size());
        for (Object[] row : rows) {
            JaasWebhookEventStatus status = (JaasWebhookEventStatus) row[0];
            long count = ((Number) row[2]).longValue();
            if (status == JaasWebhookEventStatus.PROCESSED) {
                assertEquals(2, count);
            } else {
                assertEquals(JaasWebhookEventStatus.IGNORED, status);
                assertEquals(1, count);
            }
            assertEquals(1, ((Number) row[1]).intValue());
        }
    }

    @Test
    @DisplayName("the queued count matches the App ID, the room and the whole fqn")
    void unboundCountMatchesTheExactRoom() {
        unbound(JaasWebhookEventStatus.PENDING, 0, APP_ID, ROOM, ROOM);
        unbound(JaasWebhookEventStatus.PENDING, 2, APP_ID, ROOM, ROOM);
        unbound(JaasWebhookEventStatus.PROCESSING, 1, APP_ID, ROOM, ROOM);
        unbound(JaasWebhookEventStatus.FAILED, 5, APP_ID, ROOM, ROOM);
        unbound(JaasWebhookEventStatus.PENDING, 0, APP_ID, OTHER_ROOM, OTHER_ROOM);
        unbound(JaasWebhookEventStatus.PENDING, 0, OTHER_APP_ID, ROOM, ROOM);
        unbound(JaasWebhookEventStatus.PENDING, 0, APP_ID, ROOM, OTHER_ROOM);
        entityManager.flush();

        List<Object[]> rows = eventRepository.countUnboundByStatusForRoom(APP_ID, ROOM,
                APP_ID + "/" + ROOM);

        assertTrue(rows.stream().allMatch(row -> row[1] != null && row[2] != null));
        JaasWebhookProcessingState state = webhookStateService.stateOf(session.getId(),
                meetingUrlGenerator.url(ROOM));
        assertEquals(1, state.pendingCount(), "one first wait of this room");
        assertEquals(1, state.retryWaitingCount(), "one row that already spent an attempt");
        assertEquals(1, state.processingCount());
        assertEquals(1, state.failedCount());
        assertFalse(state.isSettled());
    }

    @Test
    @DisplayName("the report of a visit counts its own queue and nothing else")
    void reportCountsOnlyTheEventsOfTheVisit() {
        JaasWebhookEvent bound = finalEvent(JaasWebhookEventStatus.PROCESSED, 1);
        bound.setVirtualSessionId(session.getId());
        unbound(JaasWebhookEventStatus.PENDING, 0, APP_ID, ROOM, ROOM);
        unbound(JaasWebhookEventStatus.PENDING, 0, APP_ID, OTHER_ROOM, OTHER_ROOM);
        unbound(JaasWebhookEventStatus.PENDING, 0, OTHER_APP_ID, ROOM, ROOM);
        entityManager.flush();

        AttendanceReportResponse report = service.report(patient.getId(), appointment.getId());

        assertEquals(1L, report.webhookProcessing().processedCount());
        assertEquals(1L, report.webhookProcessing().pendingCount());
        assertEquals(AttendanceReportStatus.INCOMPLETE, report.reportStatus());
    }

    // ---------------------------------------------------------------------------------------------
    // room identity on PostgreSQL
    // ---------------------------------------------------------------------------------------------

    @Test
    @DisplayName("a queued event of a rotated room is not the room of the visit any more")
    void rotatedRoomIsNotAttributed() {
        unbound(JaasWebhookEventStatus.PENDING, 0, APP_ID, ROOM, ROOM);
        slot.setMeetingUrl(meetingUrlGenerator.url(OTHER_ROOM));
        slotRepository.saveAndFlush(slot);

        AttendanceReportResponse report = service.report(patient.getId(), appointment.getId());

        assertEquals(0L, report.webhookProcessing().pendingCount());
        assertFalse(bindingResolver.isExactRoomOf(meetingUrlGenerator.url(ROOM), session.getId()));
    }

    @Test
    @DisplayName("a duplicated stored room is ambiguous, so no queued event is attributed")
    void ambiguousRoomIsNotAttributed() {
        AvailabilitySlot twin = new AvailabilitySlot(doctor, START.plusSeconds(7200),
                END.plusSeconds(7200), SlotSessionType.VIRTUAL);
        twin.setMeetingUrl(meetingUrlGenerator.url(ROOM));
        twin.setOpen(false);
        slotRepository.save(twin);
        Appointment twinAppointment = new Appointment(patient, doctor, twin, START.plusSeconds(7200),
                END.plusSeconds(7200), ConsultationType.VIRTUAL);
        twinAppointment.setStatus(AppointmentStatus.COMPLETED);
        appointmentRepository.save(twinAppointment);
        VirtualSession twinSession = new VirtualSession(twinAppointment);
        twinSession.setStatus(VirtualSessionStatus.COMPLETED);
        twinSession.setStartedAt(twinAppointment.getStartAt());
        twinSession.setEndedAt(twinAppointment.getEndAt());
        virtualSessionRepository.save(twinSession);
        unbound(JaasWebhookEventStatus.PENDING, 0, APP_ID, ROOM, ROOM);
        entityManager.flush();

        AttendanceReportResponse report = service.report(patient.getId(), appointment.getId());

        assertEquals(0L, report.webhookProcessing().pendingCount());
        assertFalse(bindingResolver.isExactRoomOf(meetingUrlGenerator.url(ROOM), session.getId()));
    }

    @Test
    @DisplayName("a cancelled appointment and a cancelled session both own no room")
    void cancelledVisitOwnsNoRoom() {
        unbound(JaasWebhookEventStatus.PENDING, 0, APP_ID, ROOM, ROOM);

        appointment.setStatus(AppointmentStatus.CANCELLED);
        appointment.setCancelledAt(START);
        appointmentRepository.saveAndFlush(appointment);
        assertFalse(bindingResolver.isExactRoomOf(meetingUrlGenerator.url(ROOM), session.getId()));

        appointment.setStatus(AppointmentStatus.CONFIRMED);
        appointment.setCancelledAt(null);
        appointmentRepository.saveAndFlush(appointment);
        assertTrue(bindingResolver.isExactRoomOf(meetingUrlGenerator.url(ROOM), session.getId()));

        session.cancel();   // ck_vsessions_times: a cancelled session carries no timestamp
        virtualSessionRepository.saveAndFlush(session);
        assertFalse(bindingResolver.isExactRoomOf(meetingUrlGenerator.url(ROOM), session.getId()));
    }

    // ---------------------------------------------------------------------------------------------
    // the report itself
    // ---------------------------------------------------------------------------------------------

    @Test
    @DisplayName("a settled visit with both parties is a complete report with two decimals")
    void completeReportOnPostgres() {
        connection(RoleName.DOCTOR, doctorUser.getId(), START, START.plusSeconds(1800));
        connection(RoleName.PATIENT, patient.getId(), START.plusSeconds(600),
                START.plusSeconds(1500));
        finalEvent(JaasWebhookEventStatus.PROCESSED, 1).setVirtualSessionId(session.getId());
        entityManager.flush();

        AttendanceReportResponse report = service.report(patient.getId(), appointment.getId());

        assertEquals(session.getId(), report.virtualSessionId());
        assertEquals(2700L, report.scheduledDurationSeconds());
        assertEquals(AttendanceReportStatus.COMPLETE, report.reportStatus());
        assertEquals(1L, report.webhookProcessing().processedCount());

        AttendanceParticipantResponse doctorRow = report.participants().get(0);
        assertEquals(RoleName.DOCTOR, doctorRow.role());
        assertEquals(1800L, doctorRow.attendedDurationSeconds());
        assertEquals(new BigDecimal("66.67"), doctorRow.attendancePercentage());

        AttendanceParticipantResponse patientRow = report.participants().get(1);
        assertEquals(RoleName.PATIENT, patientRow.role());
        assertEquals(new BigDecimal("33.33"), patientRow.attendancePercentage());
    }

    @Test
    @DisplayName("an open connection keeps the report incomplete and adds no duration")
    void openConnectionKeepsTheReportIncomplete() {
        connection(RoleName.DOCTOR, doctorUser.getId(), START, null);
        entityManager.flush();

        AttendanceReportResponse report = service.report(doctorUser.getId(), appointment.getId());

        assertEquals(AttendanceReportStatus.INCOMPLETE, report.reportStatus());
        assertEquals(0L, report.participants().get(0).attendedDurationSeconds());
        assertEquals(1, report.participants().get(0).openConnectionCount());
    }

    @Test
    @DisplayName("a connection without a verified identity is reported as unresolved")
    void unresolvedIdentityIsReported() {
        connection(null, null, START, START.plusSeconds(600));
        entityManager.flush();

        AttendanceReportResponse report = service.report(patient.getId(), appointment.getId());

        assertEquals(1, report.unresolvedConnectionCount());
        assertEquals(AttendanceReportStatus.INCOMPLETE, report.reportStatus());
        assertEquals(0, report.participants().get(0).connectionCount());
    }

    @Test
    @DisplayName("PostgreSQL refuses a schedule without a positive duration, so it can never exist")
    void zeroLengthScheduleCannotBeStored() {
        // `fk_appointments_slot` pins the appointment times to the slot, and `ck_slots_time_order`
        // forces every slot to end after it starts. The not-calculable branch of the report is
        // therefore defensive: on this schema a booked visit always has a positive duration.
        assertThrows(DataIntegrityViolationException.class, () -> {
            appointment.setEndAt(START);
            appointmentRepository.saveAndFlush(appointment);
        });
    }

    @Test
    @DisplayName("a visit without a session row still reports both parties with no history")
    void visitWithoutSessionRow() {
        connectionRepository.deleteAll();
        virtualSessionRepository.deleteAll();
        entityManager.flush();

        AttendanceReportResponse report = service.report(patient.getId(), appointment.getId());

        assertNull(report.virtualSessionId());
        assertEquals(AttendanceReportStatus.INCOMPLETE, report.reportStatus());
        assertEquals(2, report.participants().size());
        assertEquals(0, report.participants().get(0).connectionCount());
    }

    // ---------------------------------------------------------------------------------------------
    // access on PostgreSQL
    // ---------------------------------------------------------------------------------------------

    @Test
    @DisplayName("the doctor and the patient read their own report")
    void bothPartiesReadTheReport() {
        assertNotNull(service.report(doctorUser.getId(), appointment.getId()));
        assertNotNull(service.report(patient.getId(), appointment.getId()));
    }

    @Test
    @DisplayName("a stranger, another doctor and an unknown id all answer not found")
    void everyoneElseGetsNotFound() {
        Role patientRole = roleRepository.findByName(RoleName.PATIENT).orElseThrow();
        Role doctorRole = roleRepository.findByName(RoleName.DOCTOR).orElseThrow();
        User stranger = user("pg-report-stranger@example.com", "0077777777", "کاربر دیگر",
                patientRole);
        User otherDoctor = user("pg-report-other@example.com", "0088888888", "دکتر دیگر",
                doctorRole);

        assertThrows(ResourceNotFoundException.class,
                () -> service.report(stranger.getId(), appointment.getId()));
        assertThrows(ResourceNotFoundException.class,
                () -> service.report(otherDoctor.getId(), appointment.getId()));
        assertThrows(ResourceNotFoundException.class,
                () -> service.report(patient.getId(), 999_999L));
    }

    @Test
    @DisplayName("another appointment id does not release this report")
    void anotherAppointmentIdIsRefused() {
        AvailabilitySlot otherSlot = new AvailabilitySlot(doctor, START.plusSeconds(7200),
                END.plusSeconds(7200), SlotSessionType.VIRTUAL);
        otherSlot.setMeetingUrl(meetingUrlGenerator.url(OTHER_ROOM));
        otherSlot.setOpen(false);
        slotRepository.save(otherSlot);
        Appointment otherAppointment = new Appointment(patient, doctor, otherSlot,
                otherSlot.getStartAt(), otherSlot.getEndAt(), ConsultationType.VIRTUAL);
        otherAppointment.setStatus(AppointmentStatus.COMPLETED);
        appointmentRepository.save(otherAppointment);
        entityManager.flush();

        Role patientRole = roleRepository.findByName(RoleName.PATIENT).orElseThrow();
        User stranger = user("pg-report-idor@example.com", "0066666666", "کاربر سوم", patientRole);

        assertThrows(ResourceNotFoundException.class,
                () -> service.report(stranger.getId(), otherAppointment.getId()));
    }

    @Test
    @DisplayName("an in-person appointment has no video attendance report")
    void inPersonAppointmentIsRefused() {
        AvailabilitySlot clinicSlot = new AvailabilitySlot(doctor, START.plusSeconds(10800),
                END.plusSeconds(10800), SlotSessionType.IN_PERSON);
        clinicSlot.setLocationAddress("کلینیک تست");
        clinicSlot.setOpen(false);
        slotRepository.save(clinicSlot);
        Appointment clinicVisit = new Appointment(patient, doctor, clinicSlot,
                clinicSlot.getStartAt(), clinicSlot.getEndAt(), ConsultationType.IN_PERSON);
        clinicVisit.setStatus(AppointmentStatus.COMPLETED);
        appointmentRepository.save(clinicVisit);
        entityManager.flush();

        assertThrows(BusinessRuleViolationException.class,
                () -> service.report(patient.getId(), clinicVisit.getId()));
    }

    @Test
    @DisplayName("one account on both sides gives no participant summary")
    void oneAccountOnBothSidesGivesNoSummary() {
        Appointment ambiguous = new Appointment(doctorUser, doctor, slot, slot.getStartAt(),
                slot.getEndAt(), ConsultationType.VIRTUAL);
        ambiguous.setStatus(AppointmentStatus.COMPLETED);
        appointmentRepository.save(ambiguous);
        VirtualSession ambiguousSession = new VirtualSession(ambiguous);
        ambiguousSession.setStatus(VirtualSessionStatus.COMPLETED);
        ambiguousSession.setStartedAt(ambiguous.getStartAt());
        ambiguousSession.setEndedAt(ambiguous.getEndAt());
        virtualSessionRepository.save(ambiguousSession);
        entityManager.flush();

        AttendanceReportResponse report = service.report(doctorUser.getId(), ambiguous.getId());

        assertTrue(report.participants().isEmpty());
        assertEquals(AttendanceReportStatus.INCOMPLETE, report.reportStatus());
    }

    // ---------------------------------------------------------------------------------------------
    // query efficiency
    // ---------------------------------------------------------------------------------------------

    @Test
    @DisplayName("the report runs the same number of statements whatever the connection count is")
    void reportDoesNotQueryPerConnection() {
        connection(RoleName.DOCTOR, doctorUser.getId(), START, START.plusSeconds(600));
        connection(RoleName.PATIENT, patient.getId(), START.plusSeconds(900),
                START.plusSeconds(1500));
        finalEvent(JaasWebhookEventStatus.PROCESSED, 1).setVirtualSessionId(session.getId());
        entityManager.flush();

        long small = statementsOf(() -> service.report(patient.getId(), appointment.getId()));

        for (int index = 0; index < 10; index++) {
            connection(RoleName.DOCTOR, doctorUser.getId(), START.plusSeconds(10L * index),
                    START.plusSeconds(10L * index + 5));
        }
        entityManager.flush();
        entityManager.clear();

        long large = statementsOf(() -> service.report(patient.getId(), appointment.getId()));

        assertEquals(small, large, "a report must not run one query per participant row");
        assertTrue(small <= 10, "one report needs a small, fixed number of statements: " + small);
    }

    // ---------------------------------------------------------------------------------------------
    // helpers
    // ---------------------------------------------------------------------------------------------

    private long statementsOf(Supplier<?> action) {
        Statistics statistics = entityManagerFactory.unwrap(SessionFactory.class).getStatistics();
        statistics.clear();
        action.get();
        return statistics.getPrepareStatementCount();
    }

    private JaasParticipantConnection connection(RoleName role, Long userId, Instant joinedAt,
                                                 Instant leftAt) {
        counter++;
        JaasParticipantConnection connection = new JaasParticipantConnection(session.getId(),
                MEETING_SESSION, "pid-" + counter, "participant-" + counter + "@8x8.vc");
        connection.setJoinedAt(joinedAt);
        connection.setLeftAt(leftAt);
        connection.setParticipantUserId(userId);
        connection.setParticipantRole(role);
        return connectionRepository.save(connection);
    }

    /** A row that already ended; the caller adds the session binding when it must be bound. */
    private JaasWebhookEvent finalEvent(JaasWebhookEventStatus status, int attempts) {
        JaasWebhookEvent event = stored(status, attempts, APP_ID, ROOM, APP_ID + "/" + ROOM);
        return event;
    }

    /** A row without a binding, exactly as intake stores it before an attempt. */
    private JaasWebhookEvent unbound(JaasWebhookEventStatus status, int attempts, String appId,
                                     String room, String fqnRoom) {
        return stored(status, attempts, appId, room, appId + "/" + fqnRoom);
    }

    private JaasWebhookEvent stored(JaasWebhookEventStatus status, int attempts, String appId,
                                    String room, String fqn) {
        counter++;
        JaasWebhookEvent event = new JaasWebhookEvent("key-pg-" + counter,
                "PARTICIPANT_JOINED", 1000L + counter, "{}");
        event.setAppId(appId);
        event.setRoomName(room);
        event.setFqn(fqn);
        event.setStatus(status);
        event.setAttempts(attempts);
        if (status != JaasWebhookEventStatus.PENDING
                && status != JaasWebhookEventStatus.PROCESSING) {
            event.setProcessedAt(START);
        }
        if (status == JaasWebhookEventStatus.PROCESSING) {
            event.setClaimToken("claim-" + counter);
            event.setClaimedAt(START);
        }
        return eventRepository.save(event);
    }

    private User user(String email, String nationalId, String fullName, Role role) {
        User user = new User(email, "$2a$10$pg.integration.hash", fullName, nationalId, role);
        user.setPhone("09120000000");
        user.setPasswordChangedAt(START);
        return userRepository.save(user);
    }

    private static String envOrDefault(String name, String fallback) {
        String value = System.getenv(name);
        return value == null ? fallback : value;
    }
}
