package ir.ArkByte.hamyar.video;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Duration;
import java.time.Instant;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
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
import ir.ArkByte.hamyar.user.domain.Role;
import ir.ArkByte.hamyar.user.domain.RoleName;
import ir.ArkByte.hamyar.user.domain.User;
import ir.ArkByte.hamyar.user.repository.RoleRepository;
import ir.ArkByte.hamyar.user.repository.UserRepository;
import ir.ArkByte.hamyar.video.domain.JaasParticipantConnection;
import ir.ArkByte.hamyar.video.repository.JaasParticipantConnectionRepository;
import ir.ArkByte.hamyar.video.service.JaasAttendanceService;
import ir.ArkByte.hamyar.video.service.JaasParticipantAttendance;
import ir.ArkByte.hamyar.video.service.JaasSessionAttendance;

/**
 * Per-participant attendance of a virtual session (P2-07), against a real database.
 *
 * <p>The connection rows are inserted directly with the verified identity that P2-06 stores, so the
 * calculation is tested without the webhook pipeline. The class runs without a wrapping test
 * transaction, because the duplicate-delivery test needs a real constraint violation.</p>
 */
@DataJpaTest
@Import(JaasAttendanceService.class)
@Transactional(propagation = Propagation.NOT_SUPPORTED)
class JaasAttendanceServiceTest {

    private static final Instant T0 = Instant.parse("2026-01-15T10:00:00Z");
    private static final String MEETING_SESSION = "bcf942bf-e274-4a2b-bd7d-b34c44106add";
    private static final String OTHER_MEETING_SESSION = "9a441d60-ceaf-4eba-b0a8-a7d940a76e1b";
    private static final String ROOM = "hamyar-4f4910c3a94b4f6e8d1f0b2c3d4e5f60";

    @Autowired private JaasParticipantConnectionRepository connectionRepository;
    @Autowired private VirtualSessionRepository virtualSessionRepository;
    @Autowired private AppointmentRepository appointmentRepository;
    @Autowired private AvailabilitySlotRepository slotRepository;
    @Autowired private DoctorRepository doctorRepository;
    @Autowired private UserRepository userRepository;
    @Autowired private SpecialtyRepository specialtyRepository;
    @Autowired private RoleRepository roleRepository;
    @Autowired private JaasAttendanceService service;
    @Autowired private PlatformTransactionManager transactionManager;

    private TransactionTemplate transaction;
    private User patient;
    private User doctorUser;
    private Long sessionId;
    private int jidCounter;

    @BeforeEach
    void seedOneVirtualVisit() {
        transaction = new TransactionTemplate(transactionManager);
        jidCounter = 0;

        transaction.executeWithoutResult(status -> {
            clearAll();
            Role patientRole = role((short) 1, RoleName.PATIENT);
            Role doctorRole = role((short) 2, RoleName.DOCTOR);
            patient = user("attendance-patient@example.com", "0012345678", "بیمار تست", patientRole);
            doctorUser = user("attendance-doctor@example.com", "0098765432", "دکتر تست",
                    doctorRole);
            Specialty specialty = specialtyRepository.save(new Specialty("قلب و عروق"));
            Doctor doctor = doctorRepository.save(new Doctor(doctorUser, specialty, "LIC-ATT-1"));

            Instant startAt = T0.plusSeconds(3600);
            AvailabilitySlot slot = new AvailabilitySlot(doctor, startAt, startAt.plusSeconds(1800),
                    SlotSessionType.VIRTUAL);
            slot.setMeetingUrl("https://8x8.vc/" + ROOM);
            slotRepository.save(slot);

            Appointment appointment = new Appointment(patient, doctor, slot, startAt,
                    startAt.plusSeconds(1800), ConsultationType.VIRTUAL);
            appointment.setStatus(AppointmentStatus.CONFIRMED);
            appointmentRepository.save(appointment);
            sessionId = virtualSessionRepository.save(new VirtualSession(appointment)).getId();
        });
    }

    // ---------------------------------------------------------------------------------------------
    // basic attendance
    // ---------------------------------------------------------------------------------------------

    @Test
    @DisplayName("a doctor with one complete connection has its exact duration")
    void doctorWithOneCompleteConnection() {
        doctor(T0, T0.plusSeconds(1800));

        JaasSessionAttendance attendance = service.summarise(sessionId);

        JaasParticipantAttendance doctor = attendance.doctor();
        assertEquals(doctorUser.getId(), doctor.userId());
        assertEquals(RoleName.DOCTOR, doctor.role());
        assertEquals(T0, doctor.firstJoinAt());
        assertEquals(T0.plusSeconds(1800), doctor.lastLeaveAt());
        assertEquals(Duration.ofMinutes(30), doctor.attendedDuration());
        assertEquals(1, doctor.connectionHistoryCount());
        assertEquals(1, doctor.validCompletedCount());
        assertFalse(doctor.hasIncompleteOrInvalidConnections());
        assertEquals(0, attendance.unresolvedConnectionCount());
        assertEquals(1, attendance.connectionCount());
    }

    @Test
    @DisplayName("a patient with one complete connection has its exact duration")
    void patientWithOneCompleteConnection() {
        patient(T0, T0.plusSeconds(900));

        JaasParticipantAttendance patientAttendance = service.summarise(sessionId).patient();

        assertEquals(patient.getId(), patientAttendance.userId());
        assertEquals(RoleName.PATIENT, patientAttendance.role());
        assertEquals(T0, patientAttendance.firstJoinAt());
        assertEquals(T0.plusSeconds(900), patientAttendance.lastLeaveAt());
        assertEquals(Duration.ofMinutes(15), patientAttendance.attendedDuration());
        assertEquals(1, patientAttendance.validCompletedCount());
    }

    @Test
    @DisplayName("the doctor and the patient have independent summaries")
    void doctorAndPatientAreIndependent() {
        doctor(T0, T0.plusSeconds(1800));
        patient(T0.plusSeconds(300), T0.plusSeconds(1200));

        JaasSessionAttendance attendance = service.summarise(sessionId);

        assertEquals(Duration.ofMinutes(30), attendance.doctor().attendedDuration());
        assertEquals(Duration.ofMinutes(15), attendance.patient().attendedDuration());
        assertEquals(1, attendance.doctor().connectionHistoryCount());
        assertEquals(1, attendance.patient().connectionHistoryCount());
        assertEquals(0, attendance.unresolvedConnectionCount());
        assertEquals(2, attendance.connectionCount());
    }

    @Test
    @DisplayName("several completed connections add up, and the gap between them is not attendance")
    void severalConnectionsWithAGap() {
        doctor(T0, T0.plusSeconds(600));
        doctor(T0.plusSeconds(1800), T0.plusSeconds(2400));

        JaasParticipantAttendance doctor = service.summarise(sessionId).doctor();

        assertEquals(T0, doctor.firstJoinAt());
        assertEquals(T0.plusSeconds(2400), doctor.lastLeaveAt());
        assertEquals(Duration.ofMinutes(20), doctor.attendedDuration());
        assertEquals(Duration.ofMinutes(40), Duration.between(doctor.firstJoinAt(),
                doctor.lastLeaveAt()), "the span is longer than the attendance");
        assertEquals(2, doctor.validCompletedCount());
    }

    @Test
    @DisplayName("a participant without connections has zero counts and no claim of absence")
    void participantWithoutConnections() {
        JaasSessionAttendance attendance = service.summarise(sessionId);

        JaasParticipantAttendance doctor = attendance.doctor();
        assertEquals(0, doctor.connectionHistoryCount());
        assertEquals(0, doctor.validCompletedCount());
        assertEquals(Duration.ZERO, doctor.attendedDuration());
        assertNull(doctor.firstJoinAt());
        assertNull(doctor.lastLeaveAt());
        assertFalse(doctor.hasConnectionHistory());
        assertFalse(doctor.hasIncompleteOrInvalidConnections());
        assertEquals(0, attendance.connectionCount());
    }

    @Test
    @DisplayName("first join and last leave come from the valid completed connections only")
    void firstJoinAndLastLeave() {
        doctor(T0.plusSeconds(600), T0.plusSeconds(1200));
        doctor(T0, T0.plusSeconds(300));

        JaasParticipantAttendance doctor = service.summarise(sessionId).doctor();

        assertEquals(T0, doctor.firstJoinAt());
        assertEquals(T0.plusSeconds(1200), doctor.lastLeaveAt());
        assertEquals(Duration.ofMinutes(15), doctor.attendedDuration());
    }

    // ---------------------------------------------------------------------------------------------
    // overlapping intervals
    // ---------------------------------------------------------------------------------------------

    @Test
    @DisplayName("two overlapping connections are counted once")
    void twoOverlappingIntervals() {
        doctor(T0, T0.plusSeconds(1200));
        doctor(T0.plusSeconds(900), T0.plusSeconds(1800));

        JaasParticipantAttendance doctor = service.summarise(sessionId).doctor();

        assertEquals(Duration.ofMinutes(30), doctor.attendedDuration());
        assertEquals(2, doctor.validCompletedCount());
    }

    @Test
    @DisplayName("three connections with partial overlap give the union of the task example")
    void threeIntervalsWithPartialOverlap() {
        doctor(T0, T0.plusSeconds(1200));
        doctor(T0.plusSeconds(900), T0.plusSeconds(1800));
        doctor(T0.plusSeconds(2100), T0.plusSeconds(2700));

        JaasParticipantAttendance doctor = service.summarise(sessionId).doctor();

        // 10:00-10:30 is 30 minutes and 10:35-10:45 is 10 more; the sum of the three
        // connections would be 45 minutes.
        assertEquals(Duration.ofMinutes(40), doctor.attendedDuration(),
                "10:00-10:30 and 10:35-10:45, not 45 minutes");
        assertEquals(T0, doctor.firstJoinAt());
        assertEquals(T0.plusSeconds(2700), doctor.lastLeaveAt());
    }

    @Test
    @DisplayName("two touching connections are merged at the boundary")
    void twoTouchingIntervals() {
        doctor(T0, T0.plusSeconds(900));
        doctor(T0.plusSeconds(900), T0.plusSeconds(1800));

        assertEquals(Duration.ofMinutes(30), service.summarise(sessionId).doctor()
                .attendedDuration());
    }

    @Test
    @DisplayName("a nested connection adds no time")
    void nestedInterval() {
        doctor(T0, T0.plusSeconds(1800));
        doctor(T0.plusSeconds(300), T0.plusSeconds(600));

        assertEquals(Duration.ofMinutes(30), service.summarise(sessionId).doctor()
                .attendedDuration());
    }

    @Test
    @DisplayName("disjoint connections are summed without the gap")
    void disjointIntervals() {
        doctor(T0, T0.plusSeconds(600));
        doctor(T0.plusSeconds(1800), T0.plusSeconds(2400));

        assertEquals(Duration.ofMinutes(20), service.summarise(sessionId).doctor()
                .attendedDuration());
    }

    @Test
    @DisplayName("overlapping connections of two users are never merged")
    void differentUsersOverlapIsNotMerged() {
        doctor(T0, T0.plusSeconds(1800));
        patient(T0, T0.plusSeconds(1800));

        JaasSessionAttendance attendance = service.summarise(sessionId);

        assertEquals(Duration.ofMinutes(30), attendance.doctor().attendedDuration());
        assertEquals(Duration.ofMinutes(30), attendance.patient().attendedDuration());
        assertNotEquals(attendance.doctor().userId(), attendance.patient().userId());
    }

    @Test
    @DisplayName("the doctor and the patient are never merged into one attendance")
    void doctorAndPatientAreNeverMerged() {
        doctor(T0, T0.plusSeconds(600));
        patient(T0.plusSeconds(600), T0.plusSeconds(1200));

        JaasSessionAttendance attendance = service.summarise(sessionId);

        assertEquals(Duration.ofMinutes(10), attendance.doctor().attendedDuration());
        assertEquals(Duration.ofMinutes(10), attendance.patient().attendedDuration());
        assertEquals(RoleName.DOCTOR, attendance.doctor().role());
        assertEquals(RoleName.PATIENT, attendance.patient().role());
        assertEquals(2, attendance.connectionCount());
        assertEquals(0, attendance.unresolvedConnectionCount());
    }

    // ---------------------------------------------------------------------------------------------
    // incomplete and invalid records
    // ---------------------------------------------------------------------------------------------

    @Test
    @DisplayName("an open connection adds no duration and marks the summary incomplete")
    void openConnection() {
        doctor(T0, null);

        JaasParticipantAttendance doctor = service.summarise(sessionId).doctor();

        assertEquals(1, doctor.openCount());
        assertEquals(0, doctor.validCompletedCount());
        assertEquals(Duration.ZERO, doctor.attendedDuration());
        assertNull(doctor.firstJoinAt());
        assertNull(doctor.lastLeaveAt());
        assertTrue(doctor.hasIncompleteOrInvalidConnections());
    }

    @Test
    @DisplayName("a connection without a join time is unknown and adds no duration")
    void unknownJoin() {
        doctor(null, T0.plusSeconds(600));

        JaasParticipantAttendance doctor = service.summarise(sessionId).doctor();

        assertEquals(1, doctor.unknownJoinCount());
        assertEquals(Duration.ZERO, doctor.attendedDuration());
        assertNull(doctor.firstJoinAt());
        assertNull(doctor.lastLeaveAt());
        assertTrue(doctor.hasIncompleteOrInvalidConnections());
    }

    @Test
    @DisplayName("a leave before its join is invalid and is not repaired")
    void invalidInterval() {
        doctor(T0.plusSeconds(1800), T0);

        JaasParticipantAttendance doctor = service.summarise(sessionId).doctor();

        assertEquals(1, doctor.invalidCount());
        assertEquals(Duration.ZERO, doctor.attendedDuration());
        assertNull(doctor.firstJoinAt());
        assertNull(doctor.lastLeaveAt());
        assertTrue(doctor.hasIncompleteOrInvalidConnections());
    }

    @Test
    @DisplayName("mixed records are classified, and only the valid one is attended time")
    void mixedRecords() {
        doctor(T0, T0.plusSeconds(600));
        doctor(T0.plusSeconds(1200), null);
        doctor(null, T0.plusSeconds(1500));
        doctor(T0.plusSeconds(2400), T0.plusSeconds(1800));

        JaasParticipantAttendance doctor = service.summarise(sessionId).doctor();

        assertEquals(4, doctor.connectionHistoryCount());
        assertEquals(1, doctor.validCompletedCount());
        assertEquals(1, doctor.openCount());
        assertEquals(1, doctor.unknownJoinCount());
        assertEquals(1, doctor.invalidCount());
        assertEquals(Duration.ofMinutes(10), doctor.attendedDuration());
        assertEquals(T0, doctor.firstJoinAt());
        assertEquals(T0.plusSeconds(600), doctor.lastLeaveAt());
        assertTrue(doctor.hasIncompleteOrInvalidConnections());
    }

    @Test
    @DisplayName("an unresolved connection contributes to neither party")
    void unresolvedDoesNotContribute() {
        unresolved(T0, T0.plusSeconds(1800));

        JaasSessionAttendance attendance = service.summarise(sessionId);

        assertEquals(0, attendance.doctor().connectionHistoryCount());
        assertEquals(0, attendance.patient().connectionHistoryCount());
        assertEquals(Duration.ZERO, attendance.doctor().attendedDuration());
        assertEquals(Duration.ZERO, attendance.patient().attendedDuration());
        assertEquals(1, attendance.unresolvedConnectionCount());
        assertEquals(1, attendance.connectionCount());
        assertTrue(attendance.hasUnresolvedConnections());
    }

    @Test
    @DisplayName("every unresolved connection of the visit is counted")
    void unresolvedCountIsReported() {
        unresolved(T0, T0.plusSeconds(600));
        unresolved(T0.plusSeconds(900), null);
        doctor(T0, T0.plusSeconds(300));

        JaasSessionAttendance attendance = service.summarise(sessionId);

        assertEquals(2, attendance.unresolvedConnectionCount());
        assertEquals(3, attendance.connectionCount());
        assertEquals(1, attendance.doctor().connectionHistoryCount());
    }

    @Test
    @DisplayName("a session that cannot be loaded gives no fabricated summaries")
    void missingSessionGivesNoSummaries() {
        JaasParticipantConnection orphan = new JaasParticipantConnection(999_999L, MEETING_SESSION,
                "pid-orphan", "orphan@8x8.vc");
        orphan.setJoinedAt(T0);
        orphan.setLeftAt(T0.plusSeconds(600));
        orphan.setParticipantUserId(doctorUser.getId());
        orphan.setParticipantRole(RoleName.DOCTOR);
        connectionRepository.saveAndFlush(orphan);

        JaasSessionAttendance attendance = service.summarise(999_999L);

        assertNull(attendance.doctor());
        assertNull(attendance.patient());
        assertEquals(1, attendance.unresolvedConnectionCount());
        assertEquals(1, attendance.connectionCount());
    }

    @Test
    @DisplayName("a stored role that the appointment does not confirm is unresolved")
    void contradictoryRoleIsUnresolved() {
        JaasParticipantConnection row = new JaasParticipantConnection(sessionId, MEETING_SESSION,
                "pid-contradiction", "contradiction@8x8.vc");
        row.setJoinedAt(T0);
        row.setLeftAt(T0.plusSeconds(600));
        row.setParticipantUserId(patient.getId());
        row.setParticipantRole(RoleName.DOCTOR);
        connectionRepository.saveAndFlush(row);

        JaasSessionAttendance attendance = service.summarise(sessionId);

        assertEquals(0, attendance.doctor().connectionHistoryCount());
        assertEquals(0, attendance.patient().connectionHistoryCount());
        assertEquals(1, attendance.unresolvedConnectionCount());
    }

    // ---------------------------------------------------------------------------------------------
    // consistency
    // ---------------------------------------------------------------------------------------------

    @Test
    @DisplayName("a duplicate delivery cannot add a second row, so the duration stays the same")
    void duplicateDeliveryDoesNotIncreaseDuration() {
        JaasParticipantConnection first = doctor(T0, T0.plusSeconds(1800));

        JaasParticipantConnection duplicate = new JaasParticipantConnection(sessionId,
                first.getJaasSessionId(), first.getParticipantId(), first.getParticipantJid());
        duplicate.setJoinedAt(T0);
        duplicate.setLeftAt(T0.plusSeconds(1800));
        duplicate.setParticipantUserId(doctorUser.getId());
        duplicate.setParticipantRole(RoleName.DOCTOR);

        assertThrows(DataIntegrityViolationException.class,
                () -> connectionRepository.saveAndFlush(duplicate));

        JaasParticipantAttendance doctor = service.summarise(sessionId).doctor();
        assertEquals(1, doctor.connectionHistoryCount());
        assertEquals(Duration.ofMinutes(30), doctor.attendedDuration());
    }

    @Test
    @DisplayName("a reconnect in a new meeting session is grouped under the same user")
    void reconnectInANewMeetingSessionIsGrouped() {
        doctor(MEETING_SESSION, T0, T0.plusSeconds(600));
        doctor(OTHER_MEETING_SESSION, T0.plusSeconds(1800), T0.plusSeconds(2400));

        JaasParticipantAttendance doctor = service.summarise(sessionId).doctor();

        assertEquals(2, doctor.connectionHistoryCount());
        assertEquals(2, doctor.validCompletedCount());
        assertEquals(Duration.ofMinutes(20), doctor.attendedDuration());
        assertEquals(0, service.summarise(sessionId).unresolvedConnectionCount());
    }

    @Test
    @DisplayName("two users with similar JaaS identifiers stay separate")
    void similarJaaIdentifiersOfDifferentUsersStaySeparate() {
        JaasParticipantConnection doctorRow = new JaasParticipantConnection(sessionId,
                MEETING_SESSION, "c97cc007", "c97cc007-0000-0000-0000-000000000001@8x8.vc");
        doctorRow.setJoinedAt(T0);
        doctorRow.setLeftAt(T0.plusSeconds(1800));
        doctorRow.setParticipantUserId(doctorUser.getId());
        doctorRow.setParticipantRole(RoleName.DOCTOR);
        connectionRepository.saveAndFlush(doctorRow);

        JaasParticipantConnection patientRow = new JaasParticipantConnection(sessionId,
                MEETING_SESSION, "c97cc007", "c97cc007-0000-0000-0000-000000000002@8x8.vc");
        patientRow.setJoinedAt(T0);
        patientRow.setLeftAt(T0.plusSeconds(600));
        patientRow.setParticipantUserId(patient.getId());
        patientRow.setParticipantRole(RoleName.PATIENT);
        connectionRepository.saveAndFlush(patientRow);

        JaasSessionAttendance attendance = service.summarise(sessionId);

        assertEquals(Duration.ofMinutes(30), attendance.doctor().attendedDuration());
        assertEquals(Duration.ofMinutes(10), attendance.patient().attendedDuration());
        assertEquals(0, attendance.unresolvedConnectionCount());
    }

    @Test
    @DisplayName("a historical unresolved row stays unresolved and is not rewritten")
    void historicalUnresolvedRowStaysUnresolved() {
        JaasParticipantConnection historical = unresolved(T0, T0.plusSeconds(600));

        service.summarise(sessionId);

        JaasParticipantConnection reloaded = connectionRepository.findById(historical.getId())
                .orElseThrow();
        assertNull(reloaded.getParticipantUserId());
        assertNull(reloaded.getParticipantRole());
        assertEquals(1, service.summarise(sessionId).unresolvedConnectionCount());
    }

    @Test
    @DisplayName("a zero-duration connection is distinguishable from no connection at all")
    void zeroDurationIsDistinguishableFromNoRecords() {
        doctor(T0, T0);

        JaasSessionAttendance attendance = service.summarise(sessionId);

        JaasParticipantAttendance doctor = attendance.doctor();
        assertEquals(1, doctor.connectionHistoryCount());
        assertEquals(1, doctor.validCompletedCount());
        assertEquals(Duration.ZERO, doctor.attendedDuration());
        assertEquals(T0, doctor.firstJoinAt());
        assertEquals(T0, doctor.lastLeaveAt());

        JaasParticipantAttendance patient = attendance.patient();
        assertEquals(0, patient.connectionHistoryCount());
        assertEquals(Duration.ZERO, patient.attendedDuration());
        assertNull(patient.firstJoinAt());
        assertNotNull(doctor.userId());
    }

    // ---------------------------------------------------------------------------------------------
    // helpers
    // ---------------------------------------------------------------------------------------------

    private JaasParticipantConnection doctor(Instant joinedAt, Instant leftAt) {
        return doctor(MEETING_SESSION, joinedAt, leftAt);
    }

    private JaasParticipantConnection doctor(String jaasSessionId, Instant joinedAt,
                                             Instant leftAt) {
        return connection(doctorUser.getId(), RoleName.DOCTOR, jaasSessionId, joinedAt, leftAt);
    }

    private JaasParticipantConnection patient(Instant joinedAt, Instant leftAt) {
        return connection(patient.getId(), RoleName.PATIENT, MEETING_SESSION, joinedAt, leftAt);
    }

    private JaasParticipantConnection unresolved(Instant joinedAt, Instant leftAt) {
        return connection(null, null, MEETING_SESSION, joinedAt, leftAt);
    }

    private JaasParticipantConnection connection(Long userId, RoleName role, String jaasSessionId,
                                                 Instant joinedAt, Instant leftAt) {
        jidCounter++;
        JaasParticipantConnection connection = new JaasParticipantConnection(sessionId,
                jaasSessionId, "pid-" + jidCounter, "participant-" + jidCounter + "@8x8.vc");
        connection.setJoinedAt(joinedAt);
        connection.setLeftAt(leftAt);
        connection.setParticipantUserId(userId);
        connection.setParticipantRole(role);
        return connectionRepository.saveAndFlush(connection);
    }

    private void clearAll() {
        connectionRepository.deleteAll();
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
        user.setPasswordChangedAt(T0);
        return userRepository.save(user);
    }
}
