package ir.ArkByte.hamyar.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.time.Instant;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.context.annotation.Import;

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
import ir.ArkByte.hamyar.video.service.JaasWebhookProcessingStateService;

/**
 * Attendance report of one virtual visit (P2-08), against a real database.
 *
 * <p>The published calculation of P2-07 is imported unchanged; these tests cover the report around
 * it: the scheduled duration, the percentage, the status and the access rule.</p>
 */
@DataJpaTest
@EnableConfigurationProperties(JaasProperties.class)
@Import({JaasAttendanceService.class, AttendanceReportService.class,
        JaasWebhookProcessingStateService.class, JaasRoomBindingResolver.class,
        MeetingUrlGenerator.class})
class AttendanceReportServiceTest {

    private static final Instant START = Instant.parse("2026-12-11T10:00:00Z");
    private static final Instant END = START.plusSeconds(2700);      // 45 minutes
    private static final String MEETING_SESSION = "bcf942bf-e274-4a2b-bd7d-b34c44106add";
    private static final String ROOM = "hamyar-4f4910c3a94b4f6e8d1f0b2c3d4e5f60";
    private static final String APP_ID = "vpaas-magic-cookie-1fc542a3e4414a44b2611668195e2bfe";
    private static final String OTHER_APP_ID =
            "vpaas-magic-cookie-0000000000000000000000000000ffff";
    private static final String OTHER_ROOM = "hamyar-aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa";

    @Autowired private AppointmentRepository appointmentRepository;
    @Autowired private VirtualSessionRepository virtualSessionRepository;
    @Autowired private AvailabilitySlotRepository slotRepository;
    @Autowired private DoctorRepository doctorRepository;
    @Autowired private UserRepository userRepository;
    @Autowired private SpecialtyRepository specialtyRepository;
    @Autowired private RoleRepository roleRepository;
    @Autowired private JaasParticipantConnectionRepository connectionRepository;
    @Autowired private JaasWebhookEventRepository eventRepository;
    @Autowired private JaasProperties properties;
    @Autowired private MeetingUrlGenerator meetingUrlGenerator;
    @Autowired private AttendanceReportService service;

    private User patient;
    private User doctorUser;
    private Appointment appointment;
    private VirtualSession session;
    private int jidCounter;
    private int eventCounter;

    @BeforeEach
    void seedOneCompletedVisit() {
        jidCounter = 0;
        eventCounter = 0;
        properties.setAppId("");
        Role patientRole = role((short) 1, RoleName.PATIENT);
        Role doctorRole = role((short) 2, RoleName.DOCTOR);
        patient = user("report-patient@example.com", "0012345678", "بیمار تست", patientRole);
        doctorUser = user("report-doctor@example.com", "0098765432", "دکتر تست", doctorRole);
        Specialty specialty = specialtyRepository.save(new Specialty("قلب و عروق"));
        Doctor doctor = doctorRepository.save(new Doctor(doctorUser, specialty, "LIC-REP-1"));

        AvailabilitySlot slot = new AvailabilitySlot(doctor, START, END, SlotSessionType.VIRTUAL);
        slot.setMeetingUrl("https://8x8.vc/" + ROOM);
        slotRepository.save(slot);

        appointment = new Appointment(patient, doctor, slot, START, END, ConsultationType.VIRTUAL);
        appointment.setStatus(AppointmentStatus.CONFIRMED);
        appointmentRepository.save(appointment);

        session = new VirtualSession(appointment);
        session.setStatus(VirtualSessionStatus.COMPLETED);
        session.setStartedAt(START);
        session.setEndedAt(END);
        virtualSessionRepository.save(session);
    }

    // ---------------------------------------------------------------------------------------------
    // calculation
    // ---------------------------------------------------------------------------------------------

    @Test
    @DisplayName("a complete report carries both parties, the schedule and the percentage")
    void completeReport() {
        doctor(START, START.plusSeconds(1800));
        patient(START.plusSeconds(600), START.plusSeconds(1500));

        AttendanceReportResponse report = service.report(patient.getId(), appointment.getId());

        assertEquals(appointment.getId(), report.appointmentId());
        assertEquals(session.getId(), report.virtualSessionId());
        assertEquals(START, report.scheduledStartAt());
        assertEquals(END, report.scheduledEndAt());
        assertEquals(2700L, report.scheduledDurationSeconds());
        assertEquals(AttendanceReportStatus.COMPLETE, report.reportStatus());
        assertEquals(0, report.unresolvedConnectionCount());
        assertEquals(2, report.participants().size());

        AttendanceParticipantResponse doctor = report.participants().get(0);
        assertEquals(RoleName.DOCTOR, doctor.role());
        assertEquals(START, doctor.firstJoinAt());
        assertEquals(START.plusSeconds(1800), doctor.lastLeaveAt());
        assertEquals(1800L, doctor.attendedDurationSeconds());
        assertEquals(new BigDecimal("66.67"), doctor.attendancePercentage());
        assertEquals(1, doctor.connectionCount());
        assertEquals(1, doctor.completeConnectionCount());

        AttendanceParticipantResponse patient = report.participants().get(1);
        assertEquals(RoleName.PATIENT, patient.role());
        assertEquals(900L, patient.attendedDurationSeconds());
        assertEquals(new BigDecimal("33.33"), patient.attendancePercentage());
    }

    @Test
    @DisplayName("several connections are merged, so a gap is not counted")
    void severalConnections() {
        doctor(START, START.plusSeconds(600));
        doctor(START.plusSeconds(1800), START.plusSeconds(2400));

        AttendanceParticipantResponse doctor = service.report(doctorUser.getId(),
                appointment.getId()).participants().get(0);

        assertEquals(1200L, doctor.attendedDurationSeconds());
        assertEquals(new BigDecimal("44.44"), doctor.attendancePercentage());
        assertEquals(2, doctor.connectionCount());
        assertEquals(2, doctor.completeConnectionCount());
        assertEquals(START, doctor.firstJoinAt());
        assertEquals(START.plusSeconds(2400), doctor.lastLeaveAt());
    }

    @Test
    @DisplayName("an open connection makes the report incomplete and adds no duration")
    void openConnection() {
        doctor(START, null);

        AttendanceReportResponse report = service.report(doctorUser.getId(), appointment.getId());

        assertEquals(AttendanceReportStatus.INCOMPLETE, report.reportStatus());
        AttendanceParticipantResponse doctor = report.participants().get(0);
        assertEquals(0L, doctor.attendedDurationSeconds());
        assertEquals(1, doctor.openConnectionCount());
        assertNull(doctor.firstJoinAt());
        assertNull(doctor.lastLeaveAt());
    }

    @Test
    @DisplayName("a connection without a join time makes the report incomplete")
    void unknownJoin() {
        patient(null, START.plusSeconds(600));

        AttendanceReportResponse report = service.report(patient.getId(), appointment.getId());

        assertEquals(AttendanceReportStatus.INCOMPLETE, report.reportStatus());
        assertEquals(1, report.participants().get(1).unknownJoinConnectionCount());
        assertEquals(0L, report.participants().get(1).attendedDurationSeconds());
    }

    @Test
    @DisplayName("an invalid interval makes the report incomplete and is not counted")
    void invalidInterval() {
        doctor(START.plusSeconds(1800), START);

        AttendanceReportResponse report = service.report(doctorUser.getId(), appointment.getId());

        assertEquals(AttendanceReportStatus.INCOMPLETE, report.reportStatus());
        assertEquals(1, report.participants().get(0).invalidConnectionCount());
        assertEquals(0L, report.participants().get(0).attendedDurationSeconds());
    }

    @Test
    @DisplayName("an unresolved connection is reported and assigned to nobody")
    void unresolvedIdentity() {
        unresolved(START, START.plusSeconds(1800));

        AttendanceReportResponse report = service.report(patient.getId(), appointment.getId());

        assertEquals(AttendanceReportStatus.INCOMPLETE, report.reportStatus());
        assertEquals(1, report.unresolvedConnectionCount());
        assertEquals(0, report.participants().get(0).connectionCount());
        assertEquals(0, report.participants().get(1).connectionCount());
    }

    @Test
    @DisplayName("a visit without connections is complete with a zero percentage and no times")
    void noConnections() {
        AttendanceReportResponse report = service.report(patient.getId(), appointment.getId());

        assertEquals(AttendanceReportStatus.COMPLETE, report.reportStatus());
        AttendanceParticipantResponse doctor = report.participants().get(0);
        assertEquals(0, doctor.connectionCount());
        assertEquals(0L, doctor.attendedDurationSeconds());
        assertEquals(new BigDecimal("0.00"), doctor.attendancePercentage());
        assertNull(doctor.firstJoinAt());
        assertNull(doctor.lastLeaveAt());
        assertFalse(report.participants().isEmpty());
    }

    @Test
    @DisplayName("a zero-length connection is not the same as no connection")
    void zeroLengthConnectionIsDistinguishable() {
        doctor(START, START);

        AttendanceReportResponse report = service.report(doctorUser.getId(), appointment.getId());

        AttendanceParticipantResponse doctor = report.participants().get(0);
        assertEquals(1, doctor.connectionCount());
        assertEquals(1, doctor.completeConnectionCount());
        assertEquals(0L, doctor.attendedDurationSeconds());
        assertEquals(START, doctor.firstJoinAt());
        assertEquals(START, doctor.lastLeaveAt());
        assertEquals(0, report.participants().get(1).connectionCount());
    }

    @Test
    @DisplayName("staying longer than the booked slot gives a percentage above 100")
    void percentageAboveOneHundred() {
        doctor(START, START.plusSeconds(5400));

        AttendanceParticipantResponse doctor = service.report(doctorUser.getId(),
                appointment.getId()).participants().get(0);

        assertEquals(5400L, doctor.attendedDurationSeconds());
        assertEquals(new BigDecimal("200.00"), doctor.attendancePercentage());
    }

    @Test
    @DisplayName("a zero scheduled duration makes the percentage null and the report not calculable")
    void zeroScheduledDuration() {
        appointment.setEndAt(START);
        appointmentRepository.saveAndFlush(appointment);
        doctor(START, START.plusSeconds(600));

        AttendanceReportResponse report = service.report(doctorUser.getId(), appointment.getId());

        assertEquals(AttendanceReportStatus.NOT_CALCULABLE, report.reportStatus());
        assertNull(report.scheduledDurationSeconds());
        assertNull(report.participants().get(0).attendancePercentage());
        assertEquals(600L, report.participants().get(0).attendedDurationSeconds(),
                "the duration itself is still reported");
        assertEquals(START, report.scheduledEndAt());
    }

    @Test
    @DisplayName("a scheduled end before its start makes the percentage null")
    void negativeScheduledDuration() {
        appointment.setEndAt(START.minusSeconds(600));
        appointmentRepository.saveAndFlush(appointment);

        AttendanceReportResponse report = service.report(doctorUser.getId(), appointment.getId());

        assertEquals(AttendanceReportStatus.NOT_CALCULABLE, report.reportStatus());
        assertNull(report.scheduledDurationSeconds());
        assertNull(report.participants().get(0).attendancePercentage());
    }

    @Test
    @DisplayName("an open visit is never a complete report")
    void openVisitIsIncomplete() {
        session.setStatus(VirtualSessionStatus.IN_PROGRESS);
        session.setEndedAt(null);
        virtualSessionRepository.saveAndFlush(session);
        doctor(START, START.plusSeconds(1800));

        AttendanceReportResponse report = service.report(doctorUser.getId(), appointment.getId());

        assertEquals(AttendanceReportStatus.INCOMPLETE, report.reportStatus());
        assertEquals(new BigDecimal("66.67"), report.participants().get(0).attendancePercentage());
    }

    @Test
    @DisplayName("a visit without a session row reports both parties with no history")
    void visitWithoutSessionRow() {
        connectionRepository.deleteAll();
        virtualSessionRepository.deleteAll();

        AttendanceReportResponse report = service.report(doctorUser.getId(), appointment.getId());

        assertNull(report.virtualSessionId());
        assertEquals(AttendanceReportStatus.INCOMPLETE, report.reportStatus());
        assertEquals(2, report.participants().size());
        assertEquals(0, report.participants().get(0).connectionCount());
        assertEquals(0L, report.participants().get(0).attendedDurationSeconds());
    }

    // ---------------------------------------------------------------------------------------------
    // webhook processing state (P2-09)
    // ---------------------------------------------------------------------------------------------

    @Test
    @DisplayName("an event that waits for its first attempt makes the report incomplete")
    void pendingEventIsIncomplete() {
        withManagedRoom();
        event("PARTICIPANT_JOINED", JaasWebhookEventStatus.PENDING, 0, APP_ID, ROOM);
        doctor(START, START.plusSeconds(1800));

        AttendanceReportResponse report = service.report(doctorUser.getId(), appointment.getId());

        assertEquals(AttendanceReportStatus.INCOMPLETE, report.reportStatus());
        assertEquals(1L, report.webhookProcessing().pendingCount());
        assertEquals(0L, report.webhookProcessing().retryWaitingCount());
        assertEquals(1800L, report.participants().get(0).attendedDurationSeconds(),
                "the connections that exist are still reported");
    }

    @Test
    @DisplayName("an event owned by a worker makes the report incomplete")
    void processingEventIsIncomplete() {
        withManagedRoom();
        event("PARTICIPANT_LEFT", JaasWebhookEventStatus.PROCESSING, 1, APP_ID, ROOM);

        AttendanceReportResponse report = service.report(patient.getId(), appointment.getId());

        assertEquals(AttendanceReportStatus.INCOMPLETE, report.reportStatus());
        assertEquals(1L, report.webhookProcessing().processingCount());
        assertEquals(0L, report.webhookProcessing().pendingCount());
    }

    @Test
    @DisplayName("an event that waits for a retry makes the report incomplete and is not a first wait")
    void retryWaitingEventIsIncomplete() {
        withManagedRoom();
        event("PARTICIPANT_JOINED", JaasWebhookEventStatus.PENDING, 2, APP_ID, ROOM);

        AttendanceReportResponse report = service.report(patient.getId(), appointment.getId());

        assertEquals(AttendanceReportStatus.INCOMPLETE, report.reportStatus());
        assertEquals(1L, report.webhookProcessing().retryWaitingCount());
        assertEquals(0L, report.webhookProcessing().pendingCount());
    }

    @Test
    @DisplayName("an event that spent every attempt keeps the report incomplete")
    void failedEventIsIncomplete() {
        withManagedRoom();
        event("PARTICIPANT_LEFT", JaasWebhookEventStatus.FAILED, 5, APP_ID, ROOM);

        AttendanceReportResponse report = service.report(doctorUser.getId(), appointment.getId());

        assertEquals(AttendanceReportStatus.INCOMPLETE, report.reportStatus());
        assertEquals(1L, report.webhookProcessing().failedCount());
    }

    @Test
    @DisplayName("processed and ignored events are final and keep the report complete")
    void finalEventsKeepTheReportComplete() {
        withManagedRoom();
        event("ROOM_CREATED", JaasWebhookEventStatus.PROCESSED, 1, APP_ID, ROOM);
        event("UNKNOWN_EVENT", JaasWebhookEventStatus.IGNORED, 1, APP_ID, ROOM);

        AttendanceReportResponse report = service.report(doctorUser.getId(), appointment.getId());

        assertEquals(AttendanceReportStatus.COMPLETE, report.reportStatus());
        assertEquals(1L, report.webhookProcessing().processedCount());
        assertEquals(1L, report.webhookProcessing().ignoredCount());
    }

    @Test
    @DisplayName("an event of another room or another App ID never marks this report incomplete")
    void unrelatedEventsDoNotChangeTheReport() {
        withManagedRoom();
        event("PARTICIPANT_JOINED", JaasWebhookEventStatus.PENDING, 0, APP_ID, OTHER_ROOM);
        event("PARTICIPANT_JOINED", JaasWebhookEventStatus.PENDING, 0, OTHER_APP_ID, ROOM);

        AttendanceReportResponse report = service.report(doctorUser.getId(), appointment.getId());

        assertEquals(AttendanceReportStatus.COMPLETE, report.reportStatus());
        assertEquals(0L, report.webhookProcessing().pendingCount());
    }

    @Test
    @DisplayName("a queued event makes the report incomplete and processing it completes the report")
    void reportFollowsTheQueue() {
        withManagedRoom();
        JaasWebhookEvent queued = event("PARTICIPANT_JOINED", JaasWebhookEventStatus.PENDING, 0,
                APP_ID, ROOM);

        assertEquals(AttendanceReportStatus.INCOMPLETE,
                service.report(patient.getId(), appointment.getId()).reportStatus());

        queued.setStatus(JaasWebhookEventStatus.PROCESSED);
        queued.setAttempts(1);
        queued.setProcessedAt(START);
        queued.setVirtualSessionId(session.getId());
        eventRepository.saveAndFlush(queued);

        AttendanceReportResponse afterProcessing =
                service.report(patient.getId(), appointment.getId());
        assertEquals(AttendanceReportStatus.COMPLETE, afterProcessing.reportStatus());
        assertEquals(1L, afterProcessing.webhookProcessing().processedCount());
        assertEquals(0L, afterProcessing.webhookProcessing().pendingCount());
    }

    @Test
    @DisplayName("an unusable schedule still outranks the queue")
    void notCalculableOutranksTheQueue() {
        withManagedRoom();
        appointment.setEndAt(START);
        appointmentRepository.saveAndFlush(appointment);
        event("PARTICIPANT_JOINED", JaasWebhookEventStatus.PENDING, 0, APP_ID, ROOM);

        AttendanceReportResponse report = service.report(patient.getId(), appointment.getId());

        assertEquals(AttendanceReportStatus.NOT_CALCULABLE, report.reportStatus());
        assertEquals(1L, report.webhookProcessing().pendingCount(),
                "the queue is still visible in a not calculable report");
    }

    @Test
    @DisplayName("a queued event of a rotated room is not the room of this visit any more")
    void rotatedRoomQueueIsNotAttributed() {
        withManagedRoom();
        AvailabilitySlot slot = appointment.getSlot();
        slot.setMeetingUrl(meetingUrlGenerator.url(OTHER_ROOM));
        slotRepository.saveAndFlush(slot);
        event("PARTICIPANT_JOINED", JaasWebhookEventStatus.PENDING, 0, APP_ID, ROOM);

        AttendanceReportResponse report = service.report(patient.getId(), appointment.getId());

        assertEquals(AttendanceReportStatus.COMPLETE, report.reportStatus());
        assertEquals(0L, report.webhookProcessing().pendingCount());
    }

    // ---------------------------------------------------------------------------------------------
    // access
    // ---------------------------------------------------------------------------------------------

    @Test
    @DisplayName("the doctor of the appointment reads the report")
    void doctorReadsTheReport() {
        doctor(START, START.plusSeconds(1800));

        AttendanceReportResponse report = service.report(doctorUser.getId(), appointment.getId());

        assertEquals(2, report.participants().size());
    }

    @Test
    @DisplayName("the patient of the appointment reads the report")
    void patientReadsTheReport() {
        AttendanceReportResponse report = service.report(patient.getId(), appointment.getId());

        assertNotNull(report);
        assertEquals(appointment.getId(), report.appointmentId());
    }

    @Test
    @DisplayName("another patient cannot read someone else's report")
    void anotherPatientIsRefused() {
        Role role = roleRepository.findById((short) 1).orElseThrow();
        User stranger = user("report-stranger@example.com", "0077777777", "کاربر دیگر", role);

        assertThrows(ResourceNotFoundException.class,
                () -> service.report(stranger.getId(), appointment.getId()));
    }

    @Test
    @DisplayName("a doctor of another appointment cannot read this report")
    void unrelatedDoctorIsRefused() {
        Role role = roleRepository.findById((short) 2).orElseThrow();
        User otherDoctor = user("report-other@example.com", "0088888888", "دکتر دیگر", role);

        assertThrows(ResourceNotFoundException.class,
                () -> service.report(otherDoctor.getId(), appointment.getId()));
    }

    @Test
    @DisplayName("an unknown appointment is not found")
    void unknownAppointmentIsNotFound() {
        assertThrows(ResourceNotFoundException.class,
                () -> service.report(patient.getId(), 999_999L));
    }

    @Test
    @DisplayName("an in-person appointment has no video attendance report")
    void inPersonAppointmentIsRefused() {
        appointment.setSessionType(ConsultationType.IN_PERSON);
        appointmentRepository.saveAndFlush(appointment);

        assertThrows(BusinessRuleViolationException.class,
                () -> service.report(patient.getId(), appointment.getId()));
    }

    @Test
    @DisplayName("one account on both sides gives no fabricated participant summary")
    void oneAccountOnBothSidesGivesNoSummary() {
        Appointment ambiguous = new Appointment(doctorUser, appointment.getDoctor(),
                appointment.getSlot(), START, END, ConsultationType.VIRTUAL);
        ambiguous.setStatus(AppointmentStatus.CONFIRMED);
        appointmentRepository.saveAndFlush(ambiguous);
        VirtualSession ambiguousSession = new VirtualSession(ambiguous);
        ambiguousSession.setStatus(VirtualSessionStatus.COMPLETED);
        ambiguousSession.setStartedAt(START);
        ambiguousSession.setEndedAt(END);
        virtualSessionRepository.saveAndFlush(ambiguousSession);

        AttendanceReportResponse report = service.report(doctorUser.getId(), ambiguous.getId());

        assertTrue(report.participants().isEmpty(), "no role can be assigned");
        assertEquals(AttendanceReportStatus.INCOMPLETE, report.reportStatus());
    }

    // ---------------------------------------------------------------------------------------------
    // helpers
    // ---------------------------------------------------------------------------------------------

    /** Gives the visit a managed room of the configured App ID, so queued events can name it. */
    private void withManagedRoom() {
        properties.setAppId(APP_ID);
        AvailabilitySlot slot = appointment.getSlot();
        slot.setMeetingUrl(meetingUrlGenerator.url(ROOM));
        slotRepository.saveAndFlush(slot);
    }

    /** One stored inbox row, exactly as intake writes the room identity and the state. */
    private JaasWebhookEvent event(String eventType, JaasWebhookEventStatus status, int attempts,
                                   String appId, String room) {
        eventCounter++;
        JaasWebhookEvent event = new JaasWebhookEvent("key-report-" + eventCounter, eventType,
                1000L + eventCounter, "{}");
        event.setAppId(appId);
        event.setRoomName(room);
        event.setFqn(appId + "/" + room);
        event.setStatus(status);
        event.setAttempts(attempts);
        if (status != JaasWebhookEventStatus.PENDING
                && status != JaasWebhookEventStatus.PROCESSING) {
            event.setProcessedAt(START);
        }
        return eventRepository.saveAndFlush(event);
    }

    private void doctor(Instant joinedAt, Instant leftAt) {
        connection(doctorUser.getId(), RoleName.DOCTOR, joinedAt, leftAt);
    }

    private void patient(Instant joinedAt, Instant leftAt) {
        connection(patient.getId(), RoleName.PATIENT, joinedAt, leftAt);
    }

    private void unresolved(Instant joinedAt, Instant leftAt) {
        connection(null, null, joinedAt, leftAt);
    }

    private JaasParticipantConnection connection(Long userId, RoleName role, Instant joinedAt,
                                                 Instant leftAt) {
        jidCounter++;
        JaasParticipantConnection connection = new JaasParticipantConnection(session.getId(),
                MEETING_SESSION, "pid-" + jidCounter, "participant-" + jidCounter + "@8x8.vc");
        connection.setJoinedAt(joinedAt);
        connection.setLeftAt(leftAt);
        connection.setParticipantUserId(userId);
        connection.setParticipantRole(role);
        return connectionRepository.saveAndFlush(connection);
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
