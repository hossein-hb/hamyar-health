package ir.ArkByte.hamyar.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import ir.ArkByte.hamyar.appointment.api.dto.AppointmentPreviewRequest;
import ir.ArkByte.hamyar.appointment.api.dto.AppointmentPreviewResponse;
import ir.ArkByte.hamyar.appointment.api.dto.BookAppointmentRequest;
import ir.ArkByte.hamyar.appointment.api.dto.BookAppointmentResponse;
import ir.ArkByte.hamyar.appointment.api.dto.CancelAppointmentRequest;
import ir.ArkByte.hamyar.appointment.api.dto.RescheduleAppointmentRequest;
import ir.ArkByte.hamyar.appointment.config.AppointmentPaymentProperties;
import ir.ArkByte.hamyar.appointment.domain.Appointment;
import ir.ArkByte.hamyar.appointment.domain.AppointmentStatus;
import ir.ArkByte.hamyar.appointment.domain.ConsultationType;
import ir.ArkByte.hamyar.appointment.mapper.AppointmentMapper;
import ir.ArkByte.hamyar.appointment.repository.AppointmentRepository;
import ir.ArkByte.hamyar.appointment.service.AppointmentService;
import ir.ArkByte.hamyar.appointment.service.SessionService;
import ir.ArkByte.hamyar.assessment.repository.AiAssessmentRepository;
import ir.ArkByte.hamyar.audit.service.AuditService;
import ir.ArkByte.hamyar.common.exception.BusinessRuleViolationException;
import ir.ArkByte.hamyar.common.exception.ConflictException;
import ir.ArkByte.hamyar.common.exception.FieldValidationException;
import ir.ArkByte.hamyar.common.exception.ResourceNotFoundException;
import ir.ArkByte.hamyar.doctor.domain.AvailabilitySlot;
import ir.ArkByte.hamyar.doctor.domain.Doctor;
import ir.ArkByte.hamyar.doctor.domain.DoctorVerificationStatus;
import ir.ArkByte.hamyar.doctor.domain.SlotSessionType;
import ir.ArkByte.hamyar.doctor.domain.Specialty;
import ir.ArkByte.hamyar.doctor.mapper.DoctorMapper;
import ir.ArkByte.hamyar.doctor.repository.AvailabilitySlotRepository;
import ir.ArkByte.hamyar.doctor.repository.DoctorRepository;
import ir.ArkByte.hamyar.doctor.service.MeetingUrlGenerator;
import ir.ArkByte.hamyar.notification.domain.NotificationEntityType;
import ir.ArkByte.hamyar.notification.domain.NotificationType;
import ir.ArkByte.hamyar.notification.service.NotificationService;
import ir.ArkByte.hamyar.payment.service.CancellationFinancialService;
import ir.ArkByte.hamyar.reminder.service.ReminderService;
import ir.ArkByte.hamyar.support.TestFixtures;
import ir.ArkByte.hamyar.user.domain.RoleName;
import ir.ArkByte.hamyar.video.config.JaasProperties;
import ir.ArkByte.hamyar.user.domain.User;
import ir.ArkByte.hamyar.user.repository.UserRepository;

/** Booking, cancellation and reschedule rules of {@link AppointmentService} (API 3.5). */
@ExtendWith(MockitoExtension.class)
class AppointmentServiceTest {

    private static final long PATIENT_ID = 10L;
    private static final long DOCTOR_USER_ID = 20L;
    private static final long SLOT_ID = 5L;

    @Mock private AppointmentRepository appointmentRepository;
    @Mock private AvailabilitySlotRepository slotRepository;
    @Mock private DoctorRepository doctorRepository;
    @Mock private UserRepository userRepository;
    @Mock private AiAssessmentRepository assessmentRepository;
    @Mock private NotificationService notificationService;
    @Mock private ReminderService reminderService;
    @Mock private SessionService sessionService;
    @Mock private AuditService auditService;
    @Mock private CancellationFinancialService cancellationFinancialService;

    private AppointmentService appointmentService;
    private AppointmentPaymentProperties paymentProperties;
    private MeetingUrlGenerator meetingUrlGenerator;
    private User patient;
    private Doctor doctor;
    private AvailabilitySlot slot;
    private Appointment appointment;

    @BeforeEach
    void setUp() {
        JaasProperties jaasProperties = new JaasProperties();
        jaasProperties.setAppId("test-app");
        meetingUrlGenerator = new MeetingUrlGenerator(jaasProperties);
        paymentProperties = new AppointmentPaymentProperties();
        appointmentService = new AppointmentService(appointmentRepository, slotRepository,
                doctorRepository, userRepository, assessmentRepository,
                new AppointmentMapper(new DoctorMapper()), meetingUrlGenerator,
                notificationService, reminderService, sessionService, auditService,
                cancellationFinancialService, paymentProperties,
                Clock.fixed(TestFixtures.NOW, ZoneOffset.UTC), ZoneOffset.UTC);

        patient = TestFixtures.user(PATIENT_ID, RoleName.PATIENT);
        User doctorUser = TestFixtures.user(DOCTOR_USER_ID, RoleName.DOCTOR);
        Specialty specialty = TestFixtures.specialty(3, "Cardiology");
        doctor = TestFixtures.doctor(20L, doctorUser, specialty);
        doctor.setVerificationStatus(DoctorVerificationStatus.VERIFIED);
        slot = TestFixtures.slot(SLOT_ID, doctor);
        appointment = TestFixtures.appointment(501L, patient, doctor, slot, null);

        lenient().when(appointmentRepository.save(any(Appointment.class)))
                .thenAnswer(call -> call.getArgument(0));
    }

    @Test
    @DisplayName("booking a free future slot creates pending payment with a 15 minute hold")
    void bookingSucceeds() {
        slot.setStartAt(TestFixtures.NOW.plusSeconds(3 * 86400));
        slot.setEndAt(TestFixtures.NOW.plusSeconds(3 * 86400 + 1800));
        when(userRepository.findById(PATIENT_ID)).thenReturn(Optional.of(patient));
        when(slotRepository.findByIdForUpdate(SLOT_ID)).thenReturn(Optional.of(slot));
        when(appointmentRepository.existsBySlotIdAndStatusIn(eq(SLOT_ID), anyList()))
                .thenReturn(false);
        when(appointmentRepository.existsPatientOverlap(eq(PATIENT_ID), anyList(), any(), any()))
                .thenReturn(false);

        BookAppointmentResponse response = appointmentService.book(PATIENT_ID,
                new BookAppointmentRequest(20L, SLOT_ID, null, null, null));

        assertEquals(AppointmentStatus.PENDING_PAYMENT, response.status());
        assertEquals(TestFixtures.NOW.plusSeconds(900), response.paymentExpiresAt());
        assertEquals(ConsultationType.VIRTUAL, response.sessionType());
        assertEquals(20L, response.doctor().id().longValue());
        assertEquals(List.of(), response.reminderIds());
        assertEquals(0, new BigDecimal("400000.00").compareTo(response.priceAmount()));
        assertEquals("IRT", response.priceCurrency());
        org.mockito.ArgumentCaptor<Appointment> saved =
                org.mockito.ArgumentCaptor.forClass(Appointment.class);
        verify(appointmentRepository).save(saved.capture());
        assertEquals(AppointmentStatus.PENDING_PAYMENT, saved.getValue().getStatus());
        assertEquals(TestFixtures.NOW.plusSeconds(900), saved.getValue().getPaymentExpiresAt());
        assertEquals(0, new BigDecimal("400000.00").compareTo(saved.getValue().getPriceAmount()));
        assertEquals("IRT", saved.getValue().getPriceCurrency());
        verify(auditService).recordActor(PATIENT_ID);
        verifyNoInteractions(sessionService, reminderService, notificationService);
    }

    @Test
    @DisplayName("the payment timeout property changes the booking hold duration")
    void bookingUsesConfiguredPaymentTimeout() {
        paymentProperties.setPaymentTimeoutMinutes(30);
        slot.setStartAt(TestFixtures.NOW.plusSeconds(3 * 86400));
        slot.setEndAt(TestFixtures.NOW.plusSeconds(3 * 86400 + 1800));
        when(userRepository.findById(PATIENT_ID)).thenReturn(Optional.of(patient));
        when(slotRepository.findByIdForUpdate(SLOT_ID)).thenReturn(Optional.of(slot));
        when(appointmentRepository.existsBySlotIdAndStatusIn(eq(SLOT_ID), anyList()))
                .thenReturn(false);
        when(appointmentRepository.existsPatientOverlap(eq(PATIENT_ID), anyList(), any(), any()))
                .thenReturn(false);

        BookAppointmentResponse response = appointmentService.book(PATIENT_ID,
                new BookAppointmentRequest(20L, SLOT_ID, null, null, null));

        assertEquals(TestFixtures.NOW.plusSeconds(1800), response.paymentExpiresAt());
        org.mockito.ArgumentCaptor<Appointment> saved =
                org.mockito.ArgumentCaptor.forClass(Appointment.class);
        verify(appointmentRepository).save(saved.capture());
        assertEquals(TestFixtures.NOW.plusSeconds(1800), saved.getValue().getPaymentExpiresAt());
    }

    @Test
    @DisplayName("finalizeConfirmation opens the session, syncs the reminder and sends booking notifications")
    void finalizeConfirmationRunsPostPaymentSideEffects() {
        appointment.setStatus(AppointmentStatus.CONFIRMED);
        when(reminderService.syncAppointmentReminder(appointment))
                .thenReturn(TestFixtures.reminder(61L, patient));

        appointmentService.finalizeConfirmation(appointment);

        var ordered = inOrder(sessionService, reminderService, notificationService);
        ordered.verify(sessionService).openIfVirtual(appointment);
        ordered.verify(reminderService).syncAppointmentReminder(appointment);
        ordered.verify(notificationService).notifyAppointment(eq(patient),
                eq(NotificationType.APPOINTMENT_BOOKED), eq("نوبت ثبت شد"), anyString(),
                eq(501L), eq(appointment.getStartAt()));
        ordered.verify(notificationService).notify(eq(doctor.getUser()),
                eq(NotificationType.APPOINTMENT_BOOKED), eq("نوبت جدید"), anyString(),
                eq(NotificationEntityType.APPOINTMENT), eq(501L));
    }

    @Test
    @DisplayName("a later doctor fee change does not alter the existing appointment snapshot")
    void bookingSnapshotIsImmutableAfterFeeChange() {
        slot.setStartAt(TestFixtures.NOW.plusSeconds(3 * 86400));
        slot.setEndAt(TestFixtures.NOW.plusSeconds(3 * 86400 + 1800));
        when(userRepository.findById(PATIENT_ID)).thenReturn(Optional.of(patient));
        when(slotRepository.findByIdForUpdate(SLOT_ID)).thenReturn(Optional.of(slot));
        when(appointmentRepository.existsBySlotIdAndStatusIn(eq(SLOT_ID), anyList()))
                .thenReturn(false);
        when(appointmentRepository.existsPatientOverlap(eq(PATIENT_ID), anyList(), any(), any()))
                .thenReturn(false);

        BookAppointmentResponse response = appointmentService.book(PATIENT_ID,
                new BookAppointmentRequest(20L, SLOT_ID, ConsultationType.VIRTUAL, null, null));
        org.mockito.ArgumentCaptor<Appointment> saved =
                org.mockito.ArgumentCaptor.forClass(Appointment.class);
        verify(appointmentRepository).save(saved.capture());

        doctor.setFeeVirtual(new BigDecimal("900000.00"));

        assertEquals(AppointmentStatus.PENDING_PAYMENT, saved.getValue().getStatus());
        assertEquals(0, new BigDecimal("400000.00")
                .compareTo(saved.getValue().getPriceAmount()));
        assertEquals(0, new BigDecimal("400000.00").compareTo(response.priceAmount()));
        assertEquals("IRT", saved.getValue().getPriceCurrency());
    }

    @Test
    @DisplayName("booking is rejected when the doctor has no virtual fee")
    void bookingRejectsMissingVirtualFee() {
        doctor.setFeeVirtual(null);
        slot.setStartAt(TestFixtures.NOW.plusSeconds(3 * 86400));
        slot.setEndAt(TestFixtures.NOW.plusSeconds(3 * 86400 + 1800));
        when(userRepository.findById(PATIENT_ID)).thenReturn(Optional.of(patient));
        when(slotRepository.findByIdForUpdate(SLOT_ID)).thenReturn(Optional.of(slot));
        when(appointmentRepository.existsBySlotIdAndStatusIn(eq(SLOT_ID), anyList()))
                .thenReturn(false);

        FieldValidationException exception = assertThrows(FieldValidationException.class,
                () -> appointmentService.book(PATIENT_ID,
                        new BookAppointmentRequest(20L, SLOT_ID, ConsultationType.VIRTUAL, null, null)));

        assertEquals("VAL-010", exception.getCode());
        assertEquals(422, exception.getStatus().value());
        assertEquals("پزشک برای این نوع جلسه تعرفه‌ای تعیین نکرده است",
                exception.getFieldErrors().getFirst().message());
        assertEquals("sessionType", exception.getFieldErrors().getFirst().field());
        verify(appointmentRepository, never()).save(any(Appointment.class));
    }

    @Test
    @DisplayName("booking is rejected when the doctor has no in-person fee")
    void bookingRejectsMissingInPersonFee() {
        doctor.setFeeInPerson(null);
        TestFixtures.setField(slot, "sessionType", SlotSessionType.IN_PERSON);
        slot.setStartAt(TestFixtures.NOW.plusSeconds(3 * 86400));
        slot.setEndAt(TestFixtures.NOW.plusSeconds(3 * 86400 + 1800));
        when(userRepository.findById(PATIENT_ID)).thenReturn(Optional.of(patient));
        when(slotRepository.findByIdForUpdate(SLOT_ID)).thenReturn(Optional.of(slot));
        when(appointmentRepository.existsBySlotIdAndStatusIn(eq(SLOT_ID), anyList()))
                .thenReturn(false);

        FieldValidationException exception = assertThrows(FieldValidationException.class,
                () -> appointmentService.book(PATIENT_ID,
                        new BookAppointmentRequest(20L, SLOT_ID, ConsultationType.IN_PERSON, null, null)));

        assertEquals("VAL-010", exception.getCode());
        assertEquals("پزشک برای این نوع جلسه تعرفه‌ای تعیین نکرده است",
                exception.getFieldErrors().getFirst().message());
        verify(appointmentRepository, never()).save(any(Appointment.class));
    }

    @Test
    @DisplayName("preview returns the fee snapshot for the selected session type")
    void previewCarriesThePrice() {
        slot.setStartAt(TestFixtures.NOW.plusSeconds(3 * 86400));
        slot.setEndAt(TestFixtures.NOW.plusSeconds(3 * 86400 + 1800));
        when(slotRepository.findById(SLOT_ID)).thenReturn(Optional.of(slot));
        when(reminderService.leadTimeMinutes(PATIENT_ID)).thenReturn(60);

        AppointmentPreviewResponse response = appointmentService.preview(PATIENT_ID,
                new AppointmentPreviewRequest(20L, SLOT_ID, ConsultationType.VIRTUAL));

        assertEquals(20L, response.doctor().id().longValue());
        assertEquals(ConsultationType.VIRTUAL, response.sessionType());
        assertEquals(60, response.reminderLeadTimeMinutes());
        assertEquals(0, new BigDecimal("400000.00").compareTo(response.priceAmount()));
        assertEquals("IRT", response.priceCurrency());
        assertEquals(15, response.paymentTimeoutMinutes());
    }

    @Test
    @DisplayName("preview returns the configured payment timeout")
    void previewUsesConfiguredPaymentTimeout() {
        paymentProperties.setPaymentTimeoutMinutes(25);
        slot.setStartAt(TestFixtures.NOW.plusSeconds(3 * 86400));
        slot.setEndAt(TestFixtures.NOW.plusSeconds(3 * 86400 + 1800));
        when(slotRepository.findById(SLOT_ID)).thenReturn(Optional.of(slot));
        when(reminderService.leadTimeMinutes(PATIENT_ID)).thenReturn(60);

        AppointmentPreviewResponse response = appointmentService.preview(PATIENT_ID,
                new AppointmentPreviewRequest(20L, SLOT_ID, ConsultationType.VIRTUAL));

        assertEquals(25, response.paymentTimeoutMinutes());
    }

    @Test
    @DisplayName("preview rejects a session type without a doctor fee")
    void previewRejectsMissingFee() {
        doctor.setFeeVirtual(null);
        slot.setStartAt(TestFixtures.NOW.plusSeconds(3 * 86400));
        slot.setEndAt(TestFixtures.NOW.plusSeconds(3 * 86400 + 1800));
        when(slotRepository.findById(SLOT_ID)).thenReturn(Optional.of(slot));

        FieldValidationException exception = assertThrows(FieldValidationException.class,
                () -> appointmentService.preview(PATIENT_ID,
                        new AppointmentPreviewRequest(20L, SLOT_ID, ConsultationType.VIRTUAL)));

        assertEquals("VAL-010", exception.getCode());
        assertEquals("پزشک برای این نوع جلسه تعرفه‌ای تعیین نکرده است",
                exception.getFieldErrors().getFirst().message());
        verify(reminderService, never()).leadTimeMinutes(any());
    }

    @Test
    @DisplayName("a slot with an active appointment is reported as taken")
    void alreadyBookedSlotIsRejected() {
        when(userRepository.findById(PATIENT_ID)).thenReturn(Optional.of(patient));
        when(slotRepository.findByIdForUpdate(SLOT_ID)).thenReturn(Optional.of(slot));
        when(appointmentRepository.existsBySlotIdAndStatusIn(eq(SLOT_ID), anyList()))
                .thenReturn(true);

        ConflictException exception = assertThrows(ConflictException.class,
                () -> appointmentService.book(PATIENT_ID,
                        new BookAppointmentRequest(20L, SLOT_ID, ConsultationType.VIRTUAL, null, null)));

        assertEquals("BIZ-002", exception.getCode());
        assertEquals(409, exception.getStatus().value());
        verify(appointmentRepository, never()).save(any(Appointment.class));
        verify(appointmentRepository).existsBySlotIdAndStatusIn(eq(SLOT_ID),
                argThat(statuses -> statuses.contains(AppointmentStatus.PENDING_PAYMENT)));
        verifyNoInteractions(sessionService, reminderService, notificationService);
    }

    @Test
    @DisplayName("a window the doctor closed cannot be booked even when it looks free")
    void closedSlotIsRejected() {
        slot.setStartAt(TestFixtures.NOW.plusSeconds(3 * 86400));
        slot.setEndAt(TestFixtures.NOW.plusSeconds(3 * 86400 + 1800));
        slot.setOpen(false);
        when(userRepository.findById(PATIENT_ID)).thenReturn(Optional.of(patient));
        when(slotRepository.findByIdForUpdate(SLOT_ID)).thenReturn(Optional.of(slot));

        assertThrows(BusinessRuleViolationException.class, () -> appointmentService.book(PATIENT_ID,
                new BookAppointmentRequest(20L, SLOT_ID, ConsultationType.VIRTUAL, null, null)));
        verify(appointmentRepository, never()).save(any(Appointment.class));
    }

    @Test
    @DisplayName("a window that already started cannot be booked")
    void pastSlotIsRejected() {
        slot.setStartAt(TestFixtures.NOW.minusSeconds(1800));
        slot.setEndAt(TestFixtures.NOW.minusSeconds(1500));
        when(userRepository.findById(PATIENT_ID)).thenReturn(Optional.of(patient));
        when(slotRepository.findByIdForUpdate(SLOT_ID)).thenReturn(Optional.of(slot));

        assertThrows(BusinessRuleViolationException.class, () -> appointmentService.book(PATIENT_ID,
                new BookAppointmentRequest(20L, SLOT_ID, ConsultationType.VIRTUAL, null, null)));
        verify(appointmentRepository, never()).save(any(Appointment.class));
    }

    @Test
    @DisplayName("a slot of another doctor cannot be booked through this doctor id")
    void slotMustBelongToTheRequestedDoctor() {
        when(userRepository.findById(PATIENT_ID)).thenReturn(Optional.of(patient));
        when(slotRepository.findByIdForUpdate(SLOT_ID)).thenReturn(Optional.of(slot));

        assertThrows(BusinessRuleViolationException.class, () -> appointmentService.book(PATIENT_ID,
                new BookAppointmentRequest(99L, SLOT_ID, ConsultationType.VIRTUAL, null, null)));
    }

    @Test
    @DisplayName("a missing slot is reported as not found")
    void missingSlotIsNotFound() {
        when(userRepository.findById(PATIENT_ID)).thenReturn(Optional.of(patient));
        when(slotRepository.findByIdForUpdate(SLOT_ID)).thenReturn(Optional.empty());

        assertThrows(ResourceNotFoundException.class, () -> appointmentService.book(PATIENT_ID,
                new BookAppointmentRequest(20L, SLOT_ID, ConsultationType.VIRTUAL, null, null)));
    }

    @Test
    @DisplayName("cancelling records the actor, cancels the reminder and rotates the room")
    void cancellationSucceeds() {
        String oldRoom = slot.getMeetingUrl();
        when(appointmentRepository.findByIdForPartyForUpdate(501L, PATIENT_ID))
                .thenReturn(Optional.of(appointment));
        when(userRepository.findById(PATIENT_ID)).thenReturn(Optional.of(patient));
        when(slotRepository.save(any(AvailabilitySlot.class)))
                .thenAnswer(call -> call.getArgument(0));

        appointmentService.cancel(PATIENT_ID, 501L, new CancelAppointmentRequest("سفر"));

        assertEquals(AppointmentStatus.CANCELLED, appointment.getStatus());
        assertEquals("سفر", appointment.getCancellationReason());
        assertEquals(PATIENT_ID, appointment.getCancelledBy().getId().longValue());
        assertNotNull(appointment.getCancelledAt());
        assertNotEquals(oldRoom, slot.getMeetingUrl());
        assertTrue(meetingUrlGenerator.isGenerated(slot.getMeetingUrl()));
        assertTrue(slot.getMeetingUrl().startsWith("https://8x8.vc/test-app/"));
        verify(reminderService).cancelAppointmentReminders(appointment);
        verify(slotRepository).save(slot);
    }

    @Test
    @DisplayName("an appointment that already started cannot be cancelled")
    void startedAppointmentCannotBeCancelled() {
        appointment.setStartAt(TestFixtures.NOW.minusSeconds(60));
        when(userRepository.findById(PATIENT_ID)).thenReturn(Optional.of(patient));
        appointment.setEndAt(TestFixtures.NOW.plusSeconds(60));
        when(appointmentRepository.findByIdForPartyForUpdate(501L, PATIENT_ID))
                .thenReturn(Optional.of(appointment));

        assertThrows(ConflictException.class,
                () -> appointmentService.cancel(PATIENT_ID, 501L, new CancelAppointmentRequest(null)));
    }

    @Test
    @DisplayName("completing an appointment cancels its reminder")
    void completionCancelsTheReminder() {
        appointment.setStartAt(TestFixtures.NOW.minusSeconds(60));
        appointment.setEndAt(TestFixtures.NOW.plusSeconds(600));
        when(appointmentRepository.findByIdAndDoctorUserId(501L, DOCTOR_USER_ID))
                .thenReturn(Optional.of(appointment));

        appointmentService.complete(DOCTOR_USER_ID, 501L);

        assertEquals(AppointmentStatus.COMPLETED, appointment.getStatus());
        verify(reminderService).cancelAppointmentReminders(appointment);
    }

    @Test
    @DisplayName("a stranger cannot cancel an appointment")
    void nonPartyCannotCancel() {
        User stranger = TestFixtures.user(77L, RoleName.PATIENT);
        when(userRepository.findById(77L)).thenReturn(Optional.of(stranger));
        when(appointmentRepository.findByIdForPartyForUpdate(501L, 77L)).thenReturn(Optional.empty());

        assertThrows(ResourceNotFoundException.class,
                () -> appointmentService.cancel(77L, 501L, new CancelAppointmentRequest(null)));
    }

    @Test
    @DisplayName("the assigned doctor can cancel their appointment")
    void assignedDoctorCanCancel() {
        User doctorUser = TestFixtures.user(DOCTOR_USER_ID, RoleName.DOCTOR);
        when(userRepository.findById(DOCTOR_USER_ID)).thenReturn(Optional.of(doctorUser));
        when(appointmentRepository.findByIdForPartyForUpdate(501L, DOCTOR_USER_ID))
                .thenReturn(Optional.of(appointment));
        when(slotRepository.save(any(AvailabilitySlot.class))).thenAnswer(call -> call.getArgument(0));

        appointmentService.cancel(DOCTOR_USER_ID, 501L, new CancelAppointmentRequest("doctor reason"));

        assertEquals(AppointmentStatus.CANCELLED, appointment.getStatus());
        verify(cancellationFinancialService).recordCancellation(eq(appointment),
                eq(ir.ArkByte.hamyar.payment.domain.CancellationActor.DOCTOR), eq(doctorUser),
                eq("doctor reason"), any());
    }

    @Test
    @DisplayName("a doctor cannot cancel an appointment assigned to another doctor")
    void otherDoctorCannotCancel() {
        User otherDoctor = TestFixtures.user(21L, RoleName.DOCTOR);
        when(userRepository.findById(21L)).thenReturn(Optional.of(otherDoctor));
        when(appointmentRepository.findByIdForPartyForUpdate(501L, 21L)).thenReturn(Optional.empty());

        assertThrows(ResourceNotFoundException.class,
                () -> appointmentService.cancel(21L, 501L, new CancelAppointmentRequest(null)));
    }

    @Test
    @DisplayName("ADMIN cannot bypass the dedicated cancellation workflow through the service")
    void adminCannotUseOrdinaryCancellationService() {
        User admin = TestFixtures.user(99L, RoleName.ADMIN);
        when(userRepository.findById(99L)).thenReturn(Optional.of(admin));

        assertThrows(ir.ArkByte.hamyar.common.exception.ForbiddenOperationException.class,
                () -> appointmentService.cancel(99L, 501L, new CancelAppointmentRequest(null)));
        verify(appointmentRepository, never()).findByIdForPartyForUpdate(501L, 99L);
    }

    @Test
    @DisplayName("rescheduling cancels the old appointment, rotates its room and books the new slot")
    void rescheduleReplacesTheAppointment() {
        String oldRoom = slot.getMeetingUrl();
        AvailabilitySlot newSlot = TestFixtures.slot(6L, doctor);
        when(appointmentRepository.findByIdForPartyForUpdate(501L, PATIENT_ID))
                .thenReturn(Optional.of(appointment));
        when(slotRepository.findByIdForUpdate(6L)).thenReturn(Optional.of(newSlot));
        when(appointmentRepository.existsBySlotIdAndStatusIn(eq(6L), anyList())).thenReturn(false);
        when(userRepository.findById(PATIENT_ID)).thenReturn(Optional.of(patient));

        appointmentService.reschedule(PATIENT_ID, 501L,
                new RescheduleAppointmentRequest(6L, ConsultationType.VIRTUAL));

        verify(appointmentRepository).findByIdForPartyForUpdate(501L, PATIENT_ID);
        verify(cancellationFinancialService).assertReschedulable(appointment);
        assertEquals(AppointmentStatus.CANCELLED, appointment.getStatus());
        assertEquals("RESCHEDULED", appointment.getCancellationReason());
        assertNotEquals(oldRoom, slot.getMeetingUrl());
        assertTrue(meetingUrlGenerator.isGenerated(slot.getMeetingUrl()));
        assertTrue(slot.getMeetingUrl().startsWith("https://8x8.vc/test-app/"));
        verify(slotRepository).save(slot);
        verify(reminderService).cancelAppointmentReminders(appointment);

        org.mockito.ArgumentCaptor<Appointment> saved =
                org.mockito.ArgumentCaptor.forClass(Appointment.class);
        verify(appointmentRepository, org.mockito.Mockito.times(2)).save(saved.capture());
        Appointment replacement = saved.getAllValues().get(1);
        assertNotNull(replacement.getRescheduledFrom());
        assertEquals(501L, replacement.getRescheduledFrom().getId().longValue());
        assertEquals(newSlot.getStartAt(), replacement.getStartAt());
        assertEquals(AppointmentStatus.CONFIRMED, replacement.getStatus());
        assertNull(replacement.getPaymentExpiresAt());
        assertEquals(0, new BigDecimal("400000.00").compareTo(replacement.getPriceAmount()));
        verify(sessionService).openIfVirtual(replacement);
        verify(reminderService).syncAppointmentReminder(replacement);
    }

    @Test
    @DisplayName("a pending payment appointment cannot be rescheduled")
    void rescheduleRejectsPendingPaymentAppointment() {
        appointment.setStatus(AppointmentStatus.PENDING_PAYMENT);
        appointment.setPaymentExpiresAt(TestFixtures.NOW.plusSeconds(900));
        when(appointmentRepository.findByIdForPartyForUpdate(501L, PATIENT_ID))
                .thenReturn(Optional.of(appointment));

        ConflictException exception = assertThrows(ConflictException.class,
                () -> appointmentService.reschedule(PATIENT_ID, 501L,
                        new RescheduleAppointmentRequest(6L, ConsultationType.VIRTUAL)));

        assertEquals("BIZ-004", exception.getCode());
        assertEquals(409, exception.getStatus().value());
        assertEquals(AppointmentStatus.PENDING_PAYMENT, appointment.getStatus());
        verifyNoInteractions(slotRepository, cancellationFinancialService);
    }

    @Test
    @DisplayName("rescheduling snapshots the doctor's current fee on the replacement appointment")
    void rescheduleSnapshotsCurrentFee() {
        doctor.setFeeVirtual(new BigDecimal("700000.00"));
        AvailabilitySlot newSlot = TestFixtures.slot(6L, doctor);
        when(appointmentRepository.findByIdForPartyForUpdate(501L, PATIENT_ID))
                .thenReturn(Optional.of(appointment));
        when(slotRepository.findByIdForUpdate(6L)).thenReturn(Optional.of(newSlot));
        when(appointmentRepository.existsBySlotIdAndStatusIn(eq(6L), anyList())).thenReturn(false);
        when(userRepository.findById(PATIENT_ID)).thenReturn(Optional.of(patient));

        appointmentService.reschedule(PATIENT_ID, 501L,
                new RescheduleAppointmentRequest(6L, ConsultationType.VIRTUAL));

        org.mockito.ArgumentCaptor<Appointment> saved =
                org.mockito.ArgumentCaptor.forClass(Appointment.class);
        verify(appointmentRepository, org.mockito.Mockito.times(2)).save(saved.capture());
        Appointment replacement = saved.getAllValues().get(1);
        assertEquals(0, new BigDecimal("700000.00").compareTo(replacement.getPriceAmount()));
        assertEquals("IRT", replacement.getPriceCurrency());
        assertEquals(0, new BigDecimal("400000.00")
                .compareTo(saved.getAllValues().get(0).getPriceAmount()));
    }

    @Test
    @DisplayName("rescheduling is rejected when the doctor has no fee for the new session type")
    void rescheduleRejectsMissingFee() {
        doctor.setFeeVirtual(null);
        AvailabilitySlot newSlot = TestFixtures.slot(6L, doctor);
        when(appointmentRepository.findByIdForPartyForUpdate(501L, PATIENT_ID))
                .thenReturn(Optional.of(appointment));
        when(slotRepository.findByIdForUpdate(6L)).thenReturn(Optional.of(newSlot));
        when(appointmentRepository.existsBySlotIdAndStatusIn(eq(6L), anyList())).thenReturn(false);

        FieldValidationException exception = assertThrows(FieldValidationException.class,
                () -> appointmentService.reschedule(PATIENT_ID, 501L,
                        new RescheduleAppointmentRequest(6L, ConsultationType.VIRTUAL)));

        assertEquals("VAL-010", exception.getCode());
        assertEquals("پزشک برای این نوع جلسه تعرفه‌ای تعیین نکرده است",
                exception.getFieldErrors().getFirst().message());
        assertEquals(AppointmentStatus.CONFIRMED, appointment.getStatus());
        verify(appointmentRepository, never()).save(any(Appointment.class));
    }

    @Test
    @DisplayName("a collected appointment cannot be rescheduled without a financial decision")
    void rescheduleRejectsCollectedAppointment() {
        when(appointmentRepository.findByIdForPartyForUpdate(501L, PATIENT_ID))
                .thenReturn(Optional.of(appointment));
        org.mockito.Mockito.doThrow(ConflictException.invalidState("financially settled"))
                .when(cancellationFinancialService).assertReschedulable(appointment);

        assertThrows(ConflictException.class, () -> appointmentService.reschedule(PATIENT_ID, 501L,
                new RescheduleAppointmentRequest(6L, ConsultationType.VIRTUAL)));
        verify(slotRepository, never()).findByIdForUpdate(6L);
    }

    @Test
    @DisplayName("a reschedule onto an overlapping own appointment is rejected")
    void rescheduleBlocksOverlappingOwnAppointment() {
        AvailabilitySlot newSlot = TestFixtures.slot(6L, doctor);
        when(appointmentRepository.findByIdForPartyForUpdate(501L, PATIENT_ID))
                .thenReturn(Optional.of(appointment));
        when(slotRepository.findByIdForUpdate(6L)).thenReturn(Optional.of(newSlot));
        when(appointmentRepository.existsBySlotIdAndStatusIn(eq(6L), anyList())).thenReturn(false);
        when(appointmentRepository.existsPatientOverlap(eq(PATIENT_ID), anyList(), any(), any()))
                .thenReturn(true);

        assertThrows(ConflictException.class, () -> appointmentService.reschedule(PATIENT_ID, 501L,
                new RescheduleAppointmentRequest(6L, ConsultationType.VIRTUAL)));
    }

    @Test
    @DisplayName("a doctor who stopped accepting bookings cannot be booked")
    void doctorNotAcceptingBookingsIsRejected() {
        doctor.setAcceptingBookings(false);
        when(userRepository.findById(PATIENT_ID)).thenReturn(Optional.of(patient));
        when(slotRepository.findByIdForUpdate(SLOT_ID)).thenReturn(Optional.of(slot));

        assertThrows(BusinessRuleViolationException.class, () -> appointmentService.book(PATIENT_ID,
                new BookAppointmentRequest(20L, SLOT_ID, ConsultationType.VIRTUAL, null, null)));
    }

    @Test
    @DisplayName("a reschedule to another doctor's slot is rejected")
    void rescheduleKeepsTheDoctor() {
        User otherDoctorUser = TestFixtures.user(30L, RoleName.DOCTOR);
        Doctor otherDoctor = TestFixtures.doctor(30L, otherDoctorUser,
                TestFixtures.specialty(5, "Dermatology"));
        AvailabilitySlot foreignSlot = TestFixtures.slot(7L, otherDoctor);
        when(appointmentRepository.findByIdForPartyForUpdate(501L, PATIENT_ID))
                .thenReturn(Optional.of(appointment));
        when(slotRepository.findByIdForUpdate(7L)).thenReturn(Optional.of(foreignSlot));

        assertThrows(BusinessRuleViolationException.class, () -> appointmentService.reschedule(
                PATIENT_ID, 501L, new RescheduleAppointmentRequest(7L, null)));
    }

    @Test
    @DisplayName("a new booking returns no reminder ids and leaves reminders untouched")
    void bookingWithoutASchedulableReminderReturnsNoIds() {
        slot.setStartAt(TestFixtures.NOW.plusSeconds(3 * 86400));
        slot.setEndAt(TestFixtures.NOW.plusSeconds(3 * 86400 + 1800));
        when(userRepository.findById(PATIENT_ID)).thenReturn(Optional.of(patient));
        when(slotRepository.findByIdForUpdate(SLOT_ID)).thenReturn(Optional.of(slot));
        when(appointmentRepository.existsBySlotIdAndStatusIn(eq(SLOT_ID), anyList()))
                .thenReturn(false);
        when(appointmentRepository.existsPatientOverlap(eq(PATIENT_ID), anyList(), any(), any()))
                .thenReturn(false);

        BookAppointmentResponse response = appointmentService.book(PATIENT_ID,
                new BookAppointmentRequest(20L, SLOT_ID, null, null, null));

        assertEquals(List.of(), response.reminderIds());
        verifyNoInteractions(reminderService);
    }
}
