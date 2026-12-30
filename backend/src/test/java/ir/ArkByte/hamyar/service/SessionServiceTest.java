package ir.ArkByte.hamyar.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import ir.ArkByte.hamyar.appointment.api.dto.SessionInfoResponse;
import ir.ArkByte.hamyar.appointment.domain.Appointment;
import ir.ArkByte.hamyar.appointment.domain.AppointmentStatus;
import ir.ArkByte.hamyar.appointment.domain.ConsultationType;
import ir.ArkByte.hamyar.appointment.domain.VirtualSession;
import ir.ArkByte.hamyar.appointment.domain.VirtualSessionStatus;
import ir.ArkByte.hamyar.appointment.mapper.AppointmentMapper;
import ir.ArkByte.hamyar.appointment.repository.AppointmentRepository;
import ir.ArkByte.hamyar.appointment.repository.VirtualSessionRepository;
import ir.ArkByte.hamyar.appointment.service.SessionService;
import ir.ArkByte.hamyar.common.exception.BusinessRuleViolationException;
import ir.ArkByte.hamyar.common.exception.ConflictException;
import ir.ArkByte.hamyar.common.exception.ResourceNotFoundException;
import ir.ArkByte.hamyar.common.exception.SessionWindowException;
import ir.ArkByte.hamyar.doctor.domain.AvailabilitySlot;
import ir.ArkByte.hamyar.doctor.domain.Doctor;
import ir.ArkByte.hamyar.doctor.mapper.DoctorMapper;
import ir.ArkByte.hamyar.doctor.repository.AvailabilitySlotRepository;
import ir.ArkByte.hamyar.support.TestFixtures;
import ir.ArkByte.hamyar.user.domain.RoleName;
import ir.ArkByte.hamyar.user.domain.User;
import ir.ArkByte.hamyar.video.config.JaasProperties;
import ir.ArkByte.hamyar.video.service.JaasRoomService;
import ir.ArkByte.hamyar.video.service.JaasTokenIssuer;
import ir.ArkByte.hamyar.video.service.SignedJaasToken;

/** Who may enter a visit, when, and with which role (API 3.5.9, NFR-04). */
@ExtendWith(MockitoExtension.class)
class SessionServiceTest {

    private static final long PATIENT_ID = 42L;
    private static final long DOCTOR_USER_ID = 12L;
    private static final long APPOINTMENT_ID = 501L;
    private static final String APP_ID = "vpaas-magic-cookie-1fc542a3e4414a44b2611668195e2bfe";
    private static final String ROOM = "hamyar-4f4910c3a94b4f6e8d1f0b2c3d4e5f60";
    private static final Instant NOW = TestFixtures.NOW;

    @Mock private AppointmentRepository appointmentRepository;
    @Mock private AvailabilitySlotRepository slotRepository;
    @Mock private VirtualSessionRepository virtualSessionRepository;
    @Mock private JaasTokenIssuer tokenIssuer;
    @Mock private JaasRoomService roomService;

    private SessionService sessionService;
    private JaasProperties jaasProperties;
    private User patient;
    private Doctor doctor;
    private AvailabilitySlot slot;
    private Appointment appointment;

    @BeforeEach
    void setUp() {
        jaasProperties = new JaasProperties();
        jaasProperties.setAppId(APP_ID);
        sessionService = new SessionService(appointmentRepository, slotRepository,
                virtualSessionRepository, new AppointmentMapper(new DoctorMapper()),
                Clock.fixed(NOW, ZoneOffset.UTC), jaasProperties, tokenIssuer, roomService);

        patient = TestFixtures.user(PATIENT_ID, RoleName.PATIENT);
        doctor = TestFixtures.doctor(12L, TestFixtures.user(DOCTOR_USER_ID, RoleName.DOCTOR),
                TestFixtures.specialty(4, "قلب و عروق"));
        slot = TestFixtures.slot(345L, doctor);
        slot.setStartAt(NOW.plusSeconds(600));
        slot.setEndAt(NOW.plusSeconds(2400));
        appointment = TestFixtures.appointment(APPOINTMENT_ID, patient, doctor, slot, null);

        lenient().when(virtualSessionRepository.findByAppointmentId(APPOINTMENT_ID))
                .thenReturn(Optional.empty());
        lenient().when(virtualSessionRepository.save(any(VirtualSession.class)))
                .thenAnswer(call -> call.getArgument(0));
    }

    private void enableJaas() {
        jaasProperties.setEnabled(true);
        lenient().when(roomService.roomFor(appointment)).thenReturn(ROOM);
        lenient().when(roomService.joinUrl(ROOM))
                .thenReturn("https://8x8.vc/" + APP_ID + "/" + ROOM);
    }

    private void stubToken(Long userId, boolean moderator) {
        when(tokenIssuer.issue(eq(ROOM), eq(userId), anyString(), eq(NOW),
                eq(appointment.getEndAt()), eq(moderator)))
                .thenReturn(new SignedJaasToken("signed-token", NOW.plusSeconds(1800)));
    }

    @Test
    @DisplayName("the doctor of the visit joins as the moderator")
    void doctorGetsAModeratorToken() {
        enableJaas();
        stubToken(DOCTOR_USER_ID, true);
        when(appointmentRepository.findByIdForParty(APPOINTMENT_ID, DOCTOR_USER_ID))
                .thenReturn(Optional.of(appointment));

        SessionInfoResponse response = sessionService.session(DOCTOR_USER_ID, APPOINTMENT_ID);

        assertNotNull(response.meeting());
        assertEquals(APP_ID, response.meeting().appId());
        assertEquals("8x8.vc", response.meeting().domain());
        assertEquals(ROOM, response.meeting().room());
        assertEquals("signed-token", response.meeting().token());
        assertEquals(NOW.plusSeconds(1800), response.meeting().expiresAt());
        assertEquals("https://8x8.vc/" + APP_ID + "/" + ROOM, response.joinUrl());
        verify(tokenIssuer).issue(ROOM, DOCTOR_USER_ID, doctor.getUser().getFullName(), NOW,
                appointment.getEndAt(), true);
    }

    @Test
    @DisplayName("the patient of the visit joins without moderator rights")
    void patientGetsAParticipantToken() {
        enableJaas();
        stubToken(PATIENT_ID, false);
        when(appointmentRepository.findByIdForParty(APPOINTMENT_ID, PATIENT_ID))
                .thenReturn(Optional.of(appointment));

        SessionInfoResponse response = sessionService.session(PATIENT_ID, APPOINTMENT_ID);

        assertNotNull(response.meeting());
        assertEquals(ROOM, response.meeting().room());
        assertEquals("https://8x8.vc/" + APP_ID + "/" + ROOM, response.joinUrl());
        verify(tokenIssuer).issue(ROOM, PATIENT_ID, patient.getFullName(), NOW,
                appointment.getEndAt(), false);
    }

    @Test
    @DisplayName("a stranger is told the appointment does not exist")
    void strangerGetsNoMeeting() {
        when(appointmentRepository.findByIdForParty(APPOINTMENT_ID, 77L))
                .thenReturn(Optional.empty());

        assertThrows(ResourceNotFoundException.class,
                () -> sessionService.session(77L, APPOINTMENT_ID));
        verifyNoInteractions(tokenIssuer);
    }

    @Test
    @DisplayName("a cancelled appointment releases no token")
    void cancelledAppointmentIsRefused() {
        appointment.setStatus(AppointmentStatus.CANCELLED);
        when(appointmentRepository.findByIdForParty(APPOINTMENT_ID, PATIENT_ID))
                .thenReturn(Optional.of(appointment));

        assertThrows(ConflictException.class,
                () -> sessionService.session(PATIENT_ID, APPOINTMENT_ID));
        verifyNoInteractions(tokenIssuer);
    }

    @Test
    @DisplayName("asking more than 15 minutes early releases no token")
    void tooEarlyIsRefused() {
        appointment.setStartAt(NOW.plusSeconds(3600));
        appointment.setEndAt(NOW.plusSeconds(5400));
        when(appointmentRepository.findByIdForParty(APPOINTMENT_ID, PATIENT_ID))
                .thenReturn(Optional.of(appointment));

        assertThrows(SessionWindowException.class,
                () -> sessionService.session(PATIENT_ID, APPOINTMENT_ID));
        verifyNoInteractions(tokenIssuer);
    }

    @Test
    @DisplayName("asking after the visit ended releases no token")
    void tooLateIsRefused() {
        appointment.setStartAt(NOW.minusSeconds(3600));
        appointment.setEndAt(NOW.minusSeconds(60));
        when(appointmentRepository.findByIdForParty(APPOINTMENT_ID, PATIENT_ID))
                .thenReturn(Optional.of(appointment));

        assertThrows(SessionWindowException.class,
                () -> sessionService.session(PATIENT_ID, APPOINTMENT_ID));
    }

    @Test
    @DisplayName("an in-person visit carries no JaaS data at all")
    void inPersonVisitHasNoMeeting() {
        appointment.setSessionType(ConsultationType.IN_PERSON);
        slot.setLocationAddress("تهران، ولیعصر");
        when(appointmentRepository.findByIdForParty(APPOINTMENT_ID, PATIENT_ID))
                .thenReturn(Optional.of(appointment));

        SessionInfoResponse response = sessionService.session(PATIENT_ID, APPOINTMENT_ID);

        assertNull(response.meeting());
        assertNull(response.joinUrl());
        verifyNoInteractions(tokenIssuer, roomService);
    }

    @Test
    @DisplayName("with JaaS disabled the response keeps the persisted session, never a raw URL")
    void disabledJaasReturnsPersistedSessionWithoutMeeting() {
        slot.setMeetingUrl("https://example.com/raw-room");
        VirtualSession session = new VirtualSession(appointment);
        when(virtualSessionRepository.findByAppointmentId(APPOINTMENT_ID))
                .thenReturn(Optional.of(session));
        when(appointmentRepository.findByIdForParty(APPOINTMENT_ID, PATIENT_ID))
                .thenReturn(Optional.of(appointment));

        SessionInfoResponse response = sessionService.session(PATIENT_ID, APPOINTMENT_ID);

        assertEquals(ConsultationType.VIRTUAL, response.sessionType());
        assertEquals(appointment.getStartAt(), response.startAt());
        assertEquals(appointment.getEndAt(), response.endAt());
        assertEquals(appointment.getStatus(), response.status());
        assertNull(response.joinUrl());
        assertNull(response.meeting());
        assertEquals(VirtualSessionStatus.IN_PROGRESS, session.getStatus());
        assertEquals(NOW, session.getStartedAt());
        verify(virtualSessionRepository).save(session);
        verifyNoInteractions(tokenIssuer, roomService);
    }

    @Test
    @DisplayName("with JaaS disabled the doctor also receives the persisted session, never a raw URL")
    void disabledJaasDoctorReceivesPersistedSessionWithoutMeeting() {
        slot.setMeetingUrl("https://example.com/raw-room");
        when(appointmentRepository.findByIdForParty(APPOINTMENT_ID, DOCTOR_USER_ID))
                .thenReturn(Optional.of(appointment));

        SessionInfoResponse response = sessionService.session(DOCTOR_USER_ID, APPOINTMENT_ID);

        assertEquals(ConsultationType.VIRTUAL, response.sessionType());
        assertEquals(appointment.getStartAt(), response.startAt());
        assertEquals(appointment.getEndAt(), response.endAt());
        assertEquals(appointment.getStatus(), response.status());
        assertNull(response.joinUrl());
        assertNull(response.meeting());
        verifyNoInteractions(tokenIssuer, roomService);
    }

    @Test
    @DisplayName("with JaaS enabled the token is issued and the session is promoted")
    void enabledJaasPromotesTheScheduledSession() {
        enableJaas();
        stubToken(PATIENT_ID, false);
        VirtualSession session = new VirtualSession(appointment);
        when(virtualSessionRepository.findByAppointmentId(APPOINTMENT_ID))
                .thenReturn(Optional.of(session));
        when(appointmentRepository.findByIdForParty(APPOINTMENT_ID, PATIENT_ID))
                .thenReturn(Optional.of(appointment));

        SessionInfoResponse response = sessionService.session(PATIENT_ID, APPOINTMENT_ID);

        assertNotNull(response.meeting());
        assertEquals(VirtualSessionStatus.IN_PROGRESS, session.getStatus());
        assertEquals(NOW, session.getStartedAt());
        verify(virtualSessionRepository).save(session);
    }

    @Test
    @DisplayName("with JaaS disabled the doctor saves the link without exposing it")
    void disabledJaasUpdateLinkSavesTheLinkWithoutExposingIt() {
        slot.setMeetingUrl("https://example.com/old-room");
        when(appointmentRepository.findByIdAndDoctorUserId(APPOINTMENT_ID, DOCTOR_USER_ID))
                .thenReturn(Optional.of(appointment));

        SessionInfoResponse response = sessionService.updateLink(DOCTOR_USER_ID, APPOINTMENT_ID,
                new ir.ArkByte.hamyar.appointment.api.dto.SessionLinkRequest(
                        "https://example.com/room"));

        assertEquals("https://example.com/room", slot.getMeetingUrl());
        verify(slotRepository).save(slot);
        assertEquals(ConsultationType.VIRTUAL, response.sessionType());
        assertEquals(appointment.getStartAt(), response.startAt());
        assertEquals(appointment.getEndAt(), response.endAt());
        assertEquals(appointment.getStatus(), response.status());
        assertNull(response.joinUrl());
        assertNull(response.meeting());
        verifyNoInteractions(tokenIssuer, roomService);
    }

    @Test
    @DisplayName("with JaaS enabled the managed room is refused and the slot is untouched")
    void enabledJaasUpdateLinkIsRefused() {
        enableJaas();
        slot.setMeetingUrl("https://example.com/old-room");
        when(appointmentRepository.findByIdAndDoctorUserId(APPOINTMENT_ID, DOCTOR_USER_ID))
                .thenReturn(Optional.of(appointment));

        assertThrows(BusinessRuleViolationException.class, () -> sessionService.updateLink(
                DOCTOR_USER_ID, APPOINTMENT_ID,
                new ir.ArkByte.hamyar.appointment.api.dto.SessionLinkRequest(
                        "https://example.com/room")));

        assertEquals("https://example.com/old-room", slot.getMeetingUrl());
        verify(slotRepository, never()).save(any());
        verifyNoInteractions(tokenIssuer, roomService);
    }

    @Test
    @DisplayName("a doctor who does not own the appointment cannot update the link")
    void updateLinkRejectsANonOwner() {
        when(appointmentRepository.findByIdAndDoctorUserId(APPOINTMENT_ID, 77L))
                .thenReturn(Optional.empty());

        assertThrows(ResourceNotFoundException.class, () -> sessionService.updateLink(77L,
                APPOINTMENT_ID,
                new ir.ArkByte.hamyar.appointment.api.dto.SessionLinkRequest(
                        "https://example.com/room")));
        verifyNoInteractions(tokenIssuer, roomService);
        verify(slotRepository, never()).save(any());
    }

    @Test
    @DisplayName("an in-person appointment has no link to update")
    void updateLinkRejectsInPersonAppointment() {
        appointment.setSessionType(ConsultationType.IN_PERSON);
        when(appointmentRepository.findByIdAndDoctorUserId(APPOINTMENT_ID, DOCTOR_USER_ID))
                .thenReturn(Optional.of(appointment));

        assertThrows(BusinessRuleViolationException.class, () -> sessionService.updateLink(
                DOCTOR_USER_ID, APPOINTMENT_ID,
                new ir.ArkByte.hamyar.appointment.api.dto.SessionLinkRequest(
                        "https://example.com/room")));
        verifyNoInteractions(tokenIssuer, roomService);
        verify(slotRepository, never()).save(any());
    }

    @Test
    @DisplayName("a cancelled appointment has no link to update")
    void updateLinkRejectsAnInactiveAppointment() {
        appointment.setStatus(AppointmentStatus.CANCELLED);
        when(appointmentRepository.findByIdAndDoctorUserId(APPOINTMENT_ID, DOCTOR_USER_ID))
                .thenReturn(Optional.of(appointment));

        assertThrows(ConflictException.class, () -> sessionService.updateLink(
                DOCTOR_USER_ID, APPOINTMENT_ID,
                new ir.ArkByte.hamyar.appointment.api.dto.SessionLinkRequest(
                        "https://example.com/room")));
        verifyNoInteractions(tokenIssuer, roomService);
        verify(slotRepository, never()).save(any());
    }

    @Test
    @DisplayName("the first read inside the window promotes the session")
    void readingInsideTheWindowStartsTheSession() {
        VirtualSession session = new VirtualSession(appointment);
        when(virtualSessionRepository.findByAppointmentId(APPOINTMENT_ID))
                .thenReturn(Optional.of(session));
        when(appointmentRepository.findByIdForParty(APPOINTMENT_ID, PATIENT_ID))
                .thenReturn(Optional.of(appointment));

        sessionService.session(PATIENT_ID, APPOINTMENT_ID);

        assertEquals(VirtualSessionStatus.IN_PROGRESS, session.getStatus());
        assertEquals(NOW, session.getStartedAt());
        verify(virtualSessionRepository).save(session);
    }

    @Test
    @DisplayName("booking settles the room before any join can rotate it")
    void bookingSettlesTheRoom() {
        enableJaas();
        when(appointmentRepository.findByIdForUpdate(APPOINTMENT_ID))
                .thenReturn(Optional.of(appointment));

        sessionService.openIfVirtual(appointment);

        var order = inOrder(appointmentRepository, roomService);
        order.verify(appointmentRepository).findByIdForUpdate(APPOINTMENT_ID);
        order.verify(roomService).roomFor(appointment);
        verify(virtualSessionRepository).save(any(VirtualSession.class));
    }

    @Test
    @DisplayName("booking locks the appointment row before creating the virtual session")
    void bookingLocksAppointmentBeforeCreatingSession() {
        when(appointmentRepository.findByIdForUpdate(APPOINTMENT_ID))
                .thenReturn(Optional.of(appointment));

        sessionService.openIfVirtual(appointment);

        var order = inOrder(appointmentRepository, virtualSessionRepository);
        order.verify(appointmentRepository).findByIdForUpdate(APPOINTMENT_ID);
        order.verify(virtualSessionRepository).save(any(VirtualSession.class));
        verifyNoInteractions(roomService, tokenIssuer);
    }

    @Test
    @DisplayName("booking with JaaS disabled leaves the stored link untouched")
    void bookingKeepsTheStoredLinkWhenJaasIsOff() {
        slot.setMeetingUrl("https://meet.google.com/abc-defg-hij");
        when(appointmentRepository.findByIdForUpdate(APPOINTMENT_ID))
                .thenReturn(Optional.of(appointment));

        sessionService.openIfVirtual(appointment);

        assertEquals("https://meet.google.com/abc-defg-hij", slot.getMeetingUrl());
        verify(slotRepository, never()).save(any());
        verifyNoInteractions(roomService, tokenIssuer);
    }

    @Test
    @DisplayName("booking rejects a missing appointment before touching the session or room")
    void bookingRejectsMissingAppointment() {
        when(appointmentRepository.findByIdForUpdate(APPOINTMENT_ID))
                .thenReturn(Optional.empty());

        assertThrows(ResourceNotFoundException.class,
                () -> sessionService.openIfVirtual(appointment));

        verifyNoInteractions(virtualSessionRepository, roomService, tokenIssuer);
    }

    @Test
    @DisplayName("the shared fallback link stays independent of JaaS session creation")
    void sharedFallbackLinkStaysIndependentOfJaasSessionCreation() {
        VirtualSession session = new VirtualSession(appointment);
        session.setFallbackLinkUrl("https://meet.google.com/abc-defg-hij");
        session.setFallbackLinkExpiresAt(NOW.plusSeconds(3600));
        when(virtualSessionRepository.findByAppointmentId(APPOINTMENT_ID))
                .thenReturn(Optional.of(session));
        when(appointmentRepository.findByIdForUpdate(APPOINTMENT_ID))
                .thenReturn(Optional.of(appointment));

        sessionService.openIfVirtual(appointment);

        assertEquals("https://meet.google.com/abc-defg-hij", session.getFallbackLinkUrl());
        assertEquals(NOW.plusSeconds(3600), session.getFallbackLinkExpiresAt());
        verify(virtualSessionRepository, never()).save(any());
        verifyNoInteractions(roomService, tokenIssuer);
    }

    @Test
    @DisplayName("a failing token never leaves without the join gate")
    void noTokenBeforeTheWindowEvenWhenJaasIsOn() {
        enableJaas();
        appointment.setStartAt(NOW.plusSeconds(3600));
        appointment.setEndAt(NOW.plusSeconds(5400));
        when(appointmentRepository.findByIdForParty(APPOINTMENT_ID, PATIENT_ID))
                .thenReturn(Optional.of(appointment));

        assertThrows(SessionWindowException.class,
                () -> sessionService.session(PATIENT_ID, APPOINTMENT_ID));
        verify(tokenIssuer, never()).issue(any(), any(), any(), any(), any(), eq(true));
    }

    @Test
    @DisplayName("cancelling an online appointment leaves no session timestamp")
    void cancelledSessionKeepsNoTimestamps() {
        VirtualSession session = new VirtualSession(appointment);
        session.setStatus(VirtualSessionStatus.IN_PROGRESS);
        session.setStartedAt(NOW.minusSeconds(300));
        when(virtualSessionRepository.findByAppointmentId(APPOINTMENT_ID))
                .thenReturn(Optional.of(session));

        sessionService.end(appointment, VirtualSessionStatus.CANCELLED);

        // ck_vsessions_times: a CANCELLED row must have started_at and ended_at NULL.
        assertEquals(VirtualSessionStatus.CANCELLED, session.getStatus());
        assertNull(session.getStartedAt());
        assertNull(session.getEndedAt());
        verify(virtualSessionRepository).save(session);
    }

    @Test
    @DisplayName("a completed session keeps its start and receives a later end")
    void completedSessionKeepsItsTimestamps() {
        Instant started = NOW.minusSeconds(600);
        VirtualSession session = new VirtualSession(appointment);
        session.setStatus(VirtualSessionStatus.IN_PROGRESS);
        session.setStartedAt(started);
        when(virtualSessionRepository.findByAppointmentId(APPOINTMENT_ID))
                .thenReturn(Optional.of(session));

        sessionService.end(appointment, VirtualSessionStatus.COMPLETED);

        assertEquals(VirtualSessionStatus.COMPLETED, session.getStatus());
        assertEquals(started, session.getStartedAt());
        assertEquals(NOW, session.getEndedAt());
        assertTrue(session.getEndedAt().isAfter(session.getStartedAt()));
    }

    @Test
    @DisplayName("a visit completed without a join starts at its scheduled start")
    void completedSessionWithoutJoinUsesTheScheduledStart() {
        appointment.setStartAt(NOW.minusSeconds(60));
        appointment.setEndAt(NOW.plusSeconds(600));
        VirtualSession session = new VirtualSession(appointment);   // SCHEDULED, never opened
        when(virtualSessionRepository.findByAppointmentId(APPOINTMENT_ID))
                .thenReturn(Optional.of(session));

        sessionService.end(appointment, VirtualSessionStatus.COMPLETED);

        assertEquals(VirtualSessionStatus.COMPLETED, session.getStatus());
        assertEquals(appointment.getStartAt(), session.getStartedAt());
        assertTrue(session.getEndedAt().isAfter(session.getStartedAt()));
    }

    @Test
    @DisplayName("an in-person appointment closes no online session row")
    void inPersonAppointmentHasNoSessionRow() {
        appointment.setSessionType(ConsultationType.IN_PERSON);

        sessionService.end(appointment, VirtualSessionStatus.CANCELLED);

        verify(virtualSessionRepository, never()).findByAppointmentId(any());
    }
}
