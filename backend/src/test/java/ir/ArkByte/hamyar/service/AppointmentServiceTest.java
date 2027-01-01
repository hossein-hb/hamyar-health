package ir.ArkByte.hamyar.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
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
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;

import jakarta.persistence.EntityManager;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import ir.ArkByte.hamyar.appointment.api.dto.AppointmentPaymentSummaryResponse;
import ir.ArkByte.hamyar.appointment.api.dto.AppointmentPreviewRequest;
import ir.ArkByte.hamyar.appointment.api.dto.AppointmentPreviewResponse;
import ir.ArkByte.hamyar.appointment.api.dto.AppointmentResponse;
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
import ir.ArkByte.hamyar.appointment.service.AppointmentExpiryLockService;
import ir.ArkByte.hamyar.appointment.service.AppointmentPaymentSummaryResolver;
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
import ir.ArkByte.hamyar.payment.domain.CommissionPolicy;
import ir.ArkByte.hamyar.payment.domain.Payment;
import ir.ArkByte.hamyar.payment.domain.PaymentPurpose;
import ir.ArkByte.hamyar.payment.domain.PaymentStatus;
import ir.ArkByte.hamyar.payment.repository.CommissionPolicyRepository;
import ir.ArkByte.hamyar.payment.repository.PaymentRepository;
import ir.ArkByte.hamyar.payment.service.CancellationFinancialService;
import ir.ArkByte.hamyar.payment.service.CommissionPolicyService;
import ir.ArkByte.hamyar.reminder.service.ReminderService;
import ir.ArkByte.hamyar.support.TestFixtures;
import ir.ArkByte.hamyar.user.domain.RoleName;
import ir.ArkByte.hamyar.video.config.JaasProperties;
import ir.ArkByte.hamyar.video.config.SelfHostedJitsiProperties;
import ir.ArkByte.hamyar.video.service.JaasRoomService;
import ir.ArkByte.hamyar.video.service.SelfHostedJitsiRoomService;
import ir.ArkByte.hamyar.user.domain.User;
import ir.ArkByte.hamyar.user.repository.UserRepository;

/** Booking, cancellation and reschedule rules of {@link AppointmentService} (API 3.5). */
@ExtendWith(MockitoExtension.class)
class AppointmentServiceTest {

    private static final long PATIENT_ID = 10L;
    private static final long DOCTOR_USER_ID = 20L;
    private static final long SLOT_ID = 5L;
    private static final String SELF_HOSTED_DOMAIN = "meet.example.test";
    private static final String SELF_HOSTED_SECRET =
            "0123456789abcdef0123456789abcdef0123456789abcdef0123456789abcdef";
    private static final String SELF_HOSTED_URL = "https://" + SELF_HOSTED_DOMAIN
            + "/jitsi-4f4910c3a94b4f6e8d1f0b2c3d4e5f60";

    @Mock private AppointmentRepository appointmentRepository;
    @Mock private AppointmentExpiryLockService appointmentExpiryLockService;
    @Mock private AvailabilitySlotRepository slotRepository;
    @Mock private DoctorRepository doctorRepository;
    @Mock private UserRepository userRepository;
    @Mock private AiAssessmentRepository assessmentRepository;
    @Mock private NotificationService notificationService;
    @Mock private ReminderService reminderService;
    @Mock private SessionService sessionService;
    @Mock private AuditService auditService;
    @Mock private CancellationFinancialService cancellationFinancialService;
    @Mock private CommissionPolicyRepository commissionPolicyRepository;
    @Mock private PaymentRepository paymentRepository;
    @Mock private EntityManager entityManager;

    private AppointmentService appointmentService;
    private AppointmentPaymentProperties paymentProperties;
    private JaasProperties jaasProperties;
    private SelfHostedJitsiProperties selfHostedProperties;
    private SelfHostedJitsiRoomService selfHostedRoomService;
    private JaasRoomService jaasRoomService;
    private MeetingUrlGenerator meetingUrlGenerator;
    private CommissionPolicy commissionPolicy;
    private User patient;
    private Doctor doctor;
    private AvailabilitySlot slot;
    private Appointment appointment;

    @BeforeEach
    void setUp() {
        jaasProperties = new JaasProperties();
        jaasProperties.setAppId("test-app");
        meetingUrlGenerator = new MeetingUrlGenerator(jaasProperties);
        selfHostedProperties = new SelfHostedJitsiProperties();
        selfHostedRoomService = spy(new SelfHostedJitsiRoomService(
                selfHostedProperties, slotRepository, meetingUrlGenerator));
        jaasRoomService = spy(new JaasRoomService(meetingUrlGenerator, slotRepository,
                entityManager));
        paymentProperties = new AppointmentPaymentProperties();
        CommissionPolicyService commissionPolicyService =
                new CommissionPolicyService(commissionPolicyRepository, userRepository);
        commissionPolicy = new CommissionPolicy(1L, BigDecimal.ZERO,
                TestFixtures.user(99L, RoleName.ADMIN));
        lenient().when(commissionPolicyRepository.findFirstByActiveTrueOrderByVersionDesc())
                .thenReturn(Optional.of(commissionPolicy));
        appointmentService = new AppointmentService(appointmentRepository,
                appointmentExpiryLockService, slotRepository,
                doctorRepository, userRepository, assessmentRepository,
                new AppointmentMapper(new DoctorMapper()), jaasRoomService,
                selfHostedProperties, selfHostedRoomService,
                notificationService, reminderService, sessionService, auditService,
                cancellationFinancialService, commissionPolicyService,
                new AppointmentPaymentSummaryResolver(paymentRepository,
                        new AppointmentMapper(new DoctorMapper())),
                paymentProperties,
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
        lenient().when(slotRepository.findByIdForUpdate(SLOT_ID)).thenReturn(Optional.of(slot));
        lenient().when(entityManager.find(AvailabilitySlot.class, SLOT_ID)).thenReturn(slot);
        lenient().when(slotRepository.save(any(AvailabilitySlot.class)))
                .thenAnswer(call -> call.getArgument(0));
    }

    @Test
    @DisplayName("booking a free future slot creates pending payment with a 15 minute hold")
    void bookingSucceeds() {
        slot.setStartAt(TestFixtures.NOW.plusSeconds(3 * 86400));
        slot.setEndAt(TestFixtures.NOW.plusSeconds(3 * 86400 + 1800));
        when(userRepository.findById(PATIENT_ID)).thenReturn(Optional.of(patient));
        when(slotRepository.findByIdForUpdate(SLOT_ID)).thenReturn(Optional.of(slot));
        when(appointmentRepository.existsActiveBySlotIdAt(eq(SLOT_ID), anyList(), any()))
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
        verifyNoInteractions(sessionService, reminderService, notificationService,
                selfHostedRoomService);
    }

    @Test
    @DisplayName("booking trims the patient reason before storing it")
    void bookingTrimsReason() {
        slot.setStartAt(TestFixtures.NOW.plusSeconds(3 * 86400));
        slot.setEndAt(TestFixtures.NOW.plusSeconds(3 * 86400 + 1800));
        when(userRepository.findById(PATIENT_ID)).thenReturn(Optional.of(patient));
        when(slotRepository.findByIdForUpdate(SLOT_ID)).thenReturn(Optional.of(slot));
        when(appointmentRepository.existsActiveBySlotIdAt(eq(SLOT_ID), anyList(), any()))
                .thenReturn(false);
        when(appointmentRepository.existsPatientOverlap(eq(PATIENT_ID), anyList(), any(), any()))
                .thenReturn(false);

        appointmentService.book(PATIENT_ID, new BookAppointmentRequest(20L, SLOT_ID,
                ConsultationType.VIRTUAL, null, null, "  درد زانو  "));

        org.mockito.ArgumentCaptor<Appointment> saved =
                org.mockito.ArgumentCaptor.forClass(Appointment.class);
        verify(appointmentRepository).save(saved.capture());
        assertEquals("درد زانو", saved.getValue().getReason());
    }

    @Test
    @DisplayName("booking stores a blank patient reason as null")
    void bookingStoresBlankReasonAsNull() {
        slot.setStartAt(TestFixtures.NOW.plusSeconds(3 * 86400));
        slot.setEndAt(TestFixtures.NOW.plusSeconds(3 * 86400 + 1800));
        when(userRepository.findById(PATIENT_ID)).thenReturn(Optional.of(patient));
        when(slotRepository.findByIdForUpdate(SLOT_ID)).thenReturn(Optional.of(slot));
        when(appointmentRepository.existsActiveBySlotIdAt(eq(SLOT_ID), anyList(), any()))
                .thenReturn(false);
        when(appointmentRepository.existsPatientOverlap(eq(PATIENT_ID), anyList(), any(), any()))
                .thenReturn(false);

        appointmentService.book(PATIENT_ID, new BookAppointmentRequest(20L, SLOT_ID,
                ConsultationType.VIRTUAL, null, null, "   "));

        org.mockito.ArgumentCaptor<Appointment> saved =
                org.mockito.ArgumentCaptor.forClass(Appointment.class);
        verify(appointmentRepository).save(saved.capture());
        assertNull(saved.getValue().getReason());
    }

    @Test
    @DisplayName("detail returns updatedAt and the safe appointment payment summary")
    void detailReturnsUpdatedAtAndPaymentSummary() {
        appointment.setStatus(AppointmentStatus.CONFIRMED);
        appointment.setReason("درد قفسه سینه");
        TestFixtures.setField(appointment, "updatedAt", TestFixtures.NOW);
        Payment payment = new Payment(patient, new BigDecimal("400000.00"), "نوبت", "MOCK");
        payment.approve(doctor.getUser(), "gateway-ref", TestFixtures.NOW);
        when(appointmentRepository.findByIdForParty(501L, PATIENT_ID))
                .thenReturn(Optional.of(appointment));
        when(reminderService.reminderIdsForAppointment(501L)).thenReturn(List.of());
        when(paymentRepository.findFirstByAppointment_IdAndPurposeAndStatusInOrderByCreatedAtDescIdDesc(
                eq(501L), eq(PaymentPurpose.APPOINTMENT), anyList())).thenReturn(Optional.of(payment));

        AppointmentResponse response = appointmentService.get(PATIENT_ID, 501L);

        assertEquals(TestFixtures.NOW, response.updatedAt());
        assertEquals("درد قفسه سینه", response.reason());
        assertNull(response.patient());
        AppointmentPaymentSummaryResponse summary = response.payment();
        assertNotNull(summary);
        assertEquals(PaymentStatus.APPROVED, summary.status());
        assertEquals(0, new BigDecimal("400000.00").compareTo(summary.amount()));
        assertEquals("IRT", summary.currency());
        assertEquals(TestFixtures.NOW, summary.paidAt());
        verify(paymentRepository).findFirstByAppointment_IdAndPurposeAndStatusInOrderByCreatedAtDescIdDesc(
                eq(501L), eq(PaymentPurpose.APPOINTMENT), anyList());
        verify(paymentRepository, never()).findFirstByAppointment_IdAndPurposeOrderByCreatedAtDescIdDesc(
                any(), any());
    }

    @Test
    @DisplayName("detail gives the doctor only the privacy-safe patient block")
    void detailDoctorGetsSafePatientBlock() {
        when(appointmentRepository.findByIdForParty(501L, DOCTOR_USER_ID))
                .thenReturn(Optional.of(appointment));
        when(reminderService.reminderIdsForAppointment(501L)).thenReturn(List.of());

        AppointmentResponse response = appointmentService.get(DOCTOR_USER_ID, 501L);

        assertNotNull(response.patient());
        assertEquals(PATIENT_ID, response.patient().id().longValue());
        assertEquals(patient.getFullName(), response.patient().name());
        assertNull(response.payment());
    }

    @Test
    @DisplayName("a rescheduled replacement does not inherit its predecessor's payment")
    void detailDoesNotInheritPredecessorPayment() {
        Appointment previous = TestFixtures.appointment(500L, patient, doctor, slot, null);
        appointment.setRescheduledFrom(previous);
        Payment predecessorPayment = new Payment(patient, new BigDecimal("400000.00"), "نوبت", "MOCK");
        predecessorPayment.approve(doctor.getUser(), "gateway-ref", TestFixtures.NOW);
        when(appointmentRepository.findByIdForParty(501L, PATIENT_ID))
                .thenReturn(Optional.of(appointment));
        when(reminderService.reminderIdsForAppointment(501L)).thenReturn(List.of());
        when(paymentRepository.findFirstByAppointment_IdAndPurposeAndStatusInOrderByCreatedAtDescIdDesc(
                eq(501L), eq(PaymentPurpose.APPOINTMENT), anyList())).thenReturn(Optional.empty());
        when(paymentRepository.findFirstByAppointment_IdAndPurposeOrderByCreatedAtDescIdDesc(
                501L, PaymentPurpose.APPOINTMENT)).thenReturn(Optional.empty());
        lenient().when(paymentRepository.findFirstByAppointment_IdAndPurposeAndStatusInOrderByCreatedAtDescIdDesc(
                eq(500L), eq(PaymentPurpose.APPOINTMENT), anyList())).thenReturn(Optional.of(predecessorPayment));

        AppointmentResponse response = appointmentService.get(PATIENT_ID, 501L);

        assertNull(response.payment());
        verify(paymentRepository, never())
                .findFirstByAppointment_IdAndPurposeAndStatusInOrderByCreatedAtDescIdDesc(
                        eq(500L), any(), any());
        verify(paymentRepository, never())
                .findFirstByAppointment_IdAndPurposeOrderByCreatedAtDescIdDesc(eq(500L), any());
    }

    @Test
    @DisplayName("a late-captured predecessor payment never appears on the replacement appointment")
    void detailIgnoresLateCapturedPredecessorPayment() {
        Appointment previous = TestFixtures.appointment(500L, patient, doctor, slot, null);
        previous.setStatus(AppointmentStatus.CANCELLED);
        appointment.setRescheduledFrom(previous);
        Payment lateCaptured = new Payment(patient, new BigDecimal("400000.00"), "نوبت", "MOCK");
        lateCaptured.approve(null, "gateway-ref", TestFixtures.NOW);
        when(appointmentRepository.findByIdForParty(501L, PATIENT_ID))
                .thenReturn(Optional.of(appointment));
        when(reminderService.reminderIdsForAppointment(501L)).thenReturn(List.of());
        when(paymentRepository.findFirstByAppointment_IdAndPurposeAndStatusInOrderByCreatedAtDescIdDesc(
                eq(501L), eq(PaymentPurpose.APPOINTMENT), anyList())).thenReturn(Optional.empty());
        when(paymentRepository.findFirstByAppointment_IdAndPurposeOrderByCreatedAtDescIdDesc(
                501L, PaymentPurpose.APPOINTMENT)).thenReturn(Optional.empty());
        lenient().when(paymentRepository.findFirstByAppointment_IdAndPurposeAndStatusInOrderByCreatedAtDescIdDesc(
                eq(500L), eq(PaymentPurpose.APPOINTMENT), anyList())).thenReturn(Optional.of(lateCaptured));

        AppointmentResponse response = appointmentService.get(PATIENT_ID, 501L);

        assertNull(response.payment());
        verify(paymentRepository, never())
                .findFirstByAppointment_IdAndPurposeAndStatusInOrderByCreatedAtDescIdDesc(
                        eq(500L), any(), any());
        verify(paymentRepository, never())
                .findFirstByAppointment_IdAndPurposeOrderByCreatedAtDescIdDesc(eq(500L), any());
    }

    @Test
    @DisplayName("detail prefers the collected payment over a later failed attempt")
    void detailPrefersCollectedPaymentOverLaterFailedAttempt() {
        appointment.setStatus(AppointmentStatus.CONFIRMED);
        Payment approved = new Payment(patient, new BigDecimal("400000.00"), "نوبت", "MOCK");
        approved.approve(doctor.getUser(), "gateway-ref", TestFixtures.NOW);
        Payment laterRejected = new Payment(patient, new BigDecimal("400000.00"), "نوبت", "MOCK");
        laterRejected.reject("gateway failed");
        when(appointmentRepository.findByIdForParty(501L, PATIENT_ID))
                .thenReturn(Optional.of(appointment));
        when(reminderService.reminderIdsForAppointment(501L)).thenReturn(List.of());
        when(paymentRepository.findFirstByAppointment_IdAndPurposeAndStatusInOrderByCreatedAtDescIdDesc(
                eq(501L), eq(PaymentPurpose.APPOINTMENT), anyList())).thenReturn(Optional.of(approved));
        lenient().when(paymentRepository.findFirstByAppointment_IdAndPurposeOrderByCreatedAtDescIdDesc(
                501L, PaymentPurpose.APPOINTMENT)).thenReturn(Optional.of(laterRejected));

        AppointmentResponse response = appointmentService.get(PATIENT_ID, 501L);

        assertNotNull(response.payment());
        assertEquals(PaymentStatus.APPROVED, response.payment().status());
        assertEquals(TestFixtures.NOW, response.payment().paidAt());
        verify(paymentRepository, never()).findFirstByAppointment_IdAndPurposeOrderByCreatedAtDescIdDesc(
                any(), any());
    }

    @Test
    @DisplayName("detail reports the latest attempt only when no payment was collected")
    void detailFallsBackToLatestAttemptWhenNoCollectedPayment() {
        Payment latestRejected = new Payment(patient, new BigDecimal("400000.00"), "نوبت", "MOCK");
        latestRejected.reject("gateway failed");
        when(appointmentRepository.findByIdForParty(501L, PATIENT_ID))
                .thenReturn(Optional.of(appointment));
        when(reminderService.reminderIdsForAppointment(501L)).thenReturn(List.of());
        when(paymentRepository.findFirstByAppointment_IdAndPurposeAndStatusInOrderByCreatedAtDescIdDesc(
                eq(501L), eq(PaymentPurpose.APPOINTMENT), anyList())).thenReturn(Optional.empty());
        when(paymentRepository.findFirstByAppointment_IdAndPurposeOrderByCreatedAtDescIdDesc(
                501L, PaymentPurpose.APPOINTMENT)).thenReturn(Optional.of(latestRejected));

        AppointmentResponse response = appointmentService.get(PATIENT_ID, 501L);

        assertNotNull(response.payment());
        assertEquals(PaymentStatus.REJECTED, response.payment().status());
        assertNull(response.payment().paidAt());
    }

    @Test
    @DisplayName("an unrelated user or ADMIN cannot read appointment detail")
    void detailRejectsUnrelatedUserAndAdmin() {
        when(appointmentRepository.findByIdForParty(501L, 99L)).thenReturn(Optional.empty());

        assertThrows(ResourceNotFoundException.class,
                () -> appointmentService.get(99L, 501L));
    }

    @Test
    @DisplayName("the payment timeout property changes the booking hold duration")
    void bookingUsesConfiguredPaymentTimeout() {
        paymentProperties.setPaymentTimeoutMinutes(30);
        slot.setStartAt(TestFixtures.NOW.plusSeconds(3 * 86400));
        slot.setEndAt(TestFixtures.NOW.plusSeconds(3 * 86400 + 1800));
        when(userRepository.findById(PATIENT_ID)).thenReturn(Optional.of(patient));
        when(slotRepository.findByIdForUpdate(SLOT_ID)).thenReturn(Optional.of(slot));
        when(appointmentRepository.existsActiveBySlotIdAt(eq(SLOT_ID), anyList(), any()))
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
        when(appointmentRepository.existsActiveBySlotIdAt(eq(SLOT_ID), anyList(), any()))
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
        when(appointmentRepository.existsActiveBySlotIdAt(eq(SLOT_ID), anyList(), any()))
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
        when(appointmentRepository.existsActiveBySlotIdAt(eq(SLOT_ID), anyList(), any()))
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
    @DisplayName("preview and booking add platform commission on top of the doctor NET fee")
    void previewAndBookingTreatDoctorFeeAsNet() {
        doctor.setFeeVirtual(new BigDecimal("25000.00"));
        CommissionPolicy twelvePercent = new CommissionPolicy(2L, new BigDecimal("12.00"),
                TestFixtures.user(99L, RoleName.ADMIN));
        when(commissionPolicyRepository.findFirstByActiveTrueOrderByVersionDesc())
                .thenReturn(Optional.of(twelvePercent));
        slot.setStartAt(TestFixtures.NOW.plusSeconds(3 * 86400));
        slot.setEndAt(TestFixtures.NOW.plusSeconds(3 * 86400 + 1800));
        when(slotRepository.findById(SLOT_ID)).thenReturn(Optional.of(slot));
        when(reminderService.leadTimeMinutes(PATIENT_ID)).thenReturn(60);

        AppointmentPreviewResponse preview = appointmentService.preview(PATIENT_ID,
                new AppointmentPreviewRequest(20L, SLOT_ID, ConsultationType.VIRTUAL));

        assertEquals(0, new BigDecimal("28000.00").compareTo(preview.priceAmount()));

        when(userRepository.findById(PATIENT_ID)).thenReturn(Optional.of(patient));
        when(slotRepository.findByIdForUpdate(SLOT_ID)).thenReturn(Optional.of(slot));
        when(appointmentRepository.existsActiveBySlotIdAt(eq(SLOT_ID), anyList(), any()))
                .thenReturn(false);
        when(appointmentRepository.existsPatientOverlap(eq(PATIENT_ID), anyList(), any(), any()))
                .thenReturn(false);

        BookAppointmentResponse booked = appointmentService.book(PATIENT_ID,
                new BookAppointmentRequest(20L, SLOT_ID, ConsultationType.VIRTUAL, null, null));

        assertEquals(0, new BigDecimal("28000.00").compareTo(booked.priceAmount()));
        org.mockito.ArgumentCaptor<Appointment> saved =
                org.mockito.ArgumentCaptor.forClass(Appointment.class);
        verify(appointmentRepository).save(saved.capture());
        Appointment appointment = saved.getValue();
        assertEquals(0, new BigDecimal("28000.00").compareTo(appointment.getPriceAmount()));
        assertEquals(0, new BigDecimal("25000.00").compareTo(appointment.getDoctorNetAmount()));
        assertEquals(0, new BigDecimal("3000.00").compareTo(appointment.getCommissionAmount()));
        assertEquals(0, new BigDecimal("12.00").compareTo(appointment.getCommissionRate()));
        assertSame(twelvePercent, appointment.getCommissionPolicy());
        assertTrue(appointment.hasFinancialSnapshot());
    }

    @Test
    @DisplayName("a later commission policy change does not change an already booked appointment")
    void bookingSnapshotKeepsOriginalCommissionPolicy() {
        doctor.setFeeVirtual(new BigDecimal("25000.00"));
        CommissionPolicy policyA = new CommissionPolicy(2L, new BigDecimal("12.00"),
                TestFixtures.user(99L, RoleName.ADMIN));
        when(commissionPolicyRepository.findFirstByActiveTrueOrderByVersionDesc())
                .thenReturn(Optional.of(policyA));
        slot.setStartAt(TestFixtures.NOW.plusSeconds(3 * 86400));
        slot.setEndAt(TestFixtures.NOW.plusSeconds(3 * 86400 + 1800));
        when(userRepository.findById(PATIENT_ID)).thenReturn(Optional.of(patient));
        when(slotRepository.findByIdForUpdate(SLOT_ID)).thenReturn(Optional.of(slot));
        when(appointmentRepository.existsActiveBySlotIdAt(eq(SLOT_ID), anyList(), any()))
                .thenReturn(false);
        when(appointmentRepository.existsPatientOverlap(eq(PATIENT_ID), anyList(), any(), any()))
                .thenReturn(false);

        appointmentService.book(PATIENT_ID,
                new BookAppointmentRequest(20L, SLOT_ID, ConsultationType.VIRTUAL, null, null));
        org.mockito.ArgumentCaptor<Appointment> saved =
                org.mockito.ArgumentCaptor.forClass(Appointment.class);
        verify(appointmentRepository).save(saved.capture());
        Appointment booked = saved.getValue();

        assertSame(policyA, booked.getCommissionPolicy());
        assertEquals(0, new BigDecimal("28000.00").compareTo(booked.getPriceAmount()));
        assertEquals(0, new BigDecimal("12.00").compareTo(booked.getCommissionRate()));
        assertEquals(0, new BigDecimal("3000.00").compareTo(booked.getCommissionAmount()));
    }

    @Test
    @DisplayName("booking is rejected when no active commission policy exists")
    void bookingRequiresActiveCommissionPolicy() {
        when(commissionPolicyRepository.findFirstByActiveTrueOrderByVersionDesc())
                .thenReturn(Optional.empty());
        slot.setStartAt(TestFixtures.NOW.plusSeconds(3 * 86400));
        slot.setEndAt(TestFixtures.NOW.plusSeconds(3 * 86400 + 1800));
        when(userRepository.findById(PATIENT_ID)).thenReturn(Optional.of(patient));
        when(slotRepository.findByIdForUpdate(SLOT_ID)).thenReturn(Optional.of(slot));
        when(appointmentRepository.existsActiveBySlotIdAt(eq(SLOT_ID), anyList(), any()))
                .thenReturn(false);

        BusinessRuleViolationException exception = assertThrows(BusinessRuleViolationException.class,
                () -> appointmentService.book(PATIENT_ID,
                        new BookAppointmentRequest(20L, SLOT_ID, ConsultationType.VIRTUAL, null, null)));

        assertEquals("BIZ-010", exception.getCode());
        verify(appointmentRepository, never()).save(any(Appointment.class));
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
        when(appointmentRepository.existsActiveBySlotIdAt(eq(SLOT_ID), anyList(), any()))
                .thenReturn(true);

        ConflictException exception = assertThrows(ConflictException.class,
                () -> appointmentService.book(PATIENT_ID,
                        new BookAppointmentRequest(20L, SLOT_ID, ConsultationType.VIRTUAL, null, null)));

        assertEquals("BIZ-002", exception.getCode());
        assertEquals(409, exception.getStatus().value());
        verify(appointmentRepository, never()).save(any(Appointment.class));
        verify(appointmentRepository).existsActiveBySlotIdAt(eq(SLOT_ID),
                argThat(statuses -> statuses.contains(AppointmentStatus.PENDING_PAYMENT)), any());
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
        verify(jaasRoomService).rotateGeneratedRoom(slot);
        verify(slotRepository).save(slot);
    }

    @Test
    @DisplayName("cancelling a visit with a Shared Fallback Link never rotates the slot link")
    void cancellationDoesNotRotateSharedFallbackLink() {
        String fallbackUrl = "https://meet.google.com/abc-defg-hij";
        slot.setMeetingUrl(fallbackUrl);
        when(appointmentRepository.findByIdForPartyForUpdate(501L, PATIENT_ID))
                .thenReturn(Optional.of(appointment));
        when(userRepository.findById(PATIENT_ID)).thenReturn(Optional.of(patient));

        appointmentService.cancel(PATIENT_ID, 501L, new CancelAppointmentRequest("سفر"));

        assertEquals(fallbackUrl, slot.getMeetingUrl());
        verify(jaasRoomService).rotateGeneratedRoom(slot);
        verify(slotRepository, never()).save(any(AvailabilitySlot.class));
    }

    @Test
    @DisplayName("cancelling a visit with a Self-hosted Jitsi room never rotates the slot link")
    void cancellationDoesNotRotateSelfHostedRoom() {
        enableSelfHosted();
        slot.setMeetingUrl(SELF_HOSTED_URL);
        when(appointmentRepository.findByIdForPartyForUpdate(501L, PATIENT_ID))
                .thenReturn(Optional.of(appointment));
        when(userRepository.findById(PATIENT_ID)).thenReturn(Optional.of(patient));

        appointmentService.cancel(PATIENT_ID, 501L, new CancelAppointmentRequest("سفر"));

        assertEquals(SELF_HOSTED_URL, slot.getMeetingUrl());
        verify(jaasRoomService).rotateGeneratedRoom(slot);
        verify(slotRepository, never()).save(any(AvailabilitySlot.class));
        verifyNoInteractions(selfHostedRoomService);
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
        appointment.setReason("درد زانو");
        AvailabilitySlot newSlot = TestFixtures.slot(6L, doctor);
        when(appointmentRepository.findByIdForPartyForUpdate(501L, PATIENT_ID))
                .thenReturn(Optional.of(appointment));
        when(slotRepository.findByIdForUpdate(6L)).thenReturn(Optional.of(newSlot));
        when(appointmentRepository.existsActiveBySlotIdAt(eq(6L), anyList(), any())).thenReturn(false);
        when(userRepository.findById(PATIENT_ID)).thenReturn(Optional.of(patient));

        appointmentService.reschedule(PATIENT_ID, 501L,
                new RescheduleAppointmentRequest(6L, ConsultationType.VIRTUAL));

        verify(appointmentRepository).findByIdForPartyForUpdate(501L, PATIENT_ID);
        verify(cancellationFinancialService).assertReschedulable(appointment);
        verify(appointmentExpiryLockService).expireDue(6L, PATIENT_ID, null, TestFixtures.NOW);
        assertEquals(AppointmentStatus.CANCELLED, appointment.getStatus());
        assertEquals("RESCHEDULED", appointment.getCancellationReason());
        assertNotEquals(oldRoom, slot.getMeetingUrl());
        assertTrue(meetingUrlGenerator.isGenerated(slot.getMeetingUrl()));
        assertTrue(slot.getMeetingUrl().startsWith("https://8x8.vc/test-app/"));
        verify(jaasRoomService).rotateGeneratedRoom(slot);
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
        assertEquals("درد زانو", replacement.getReason());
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
        when(appointmentRepository.existsActiveBySlotIdAt(eq(6L), anyList(), any())).thenReturn(false);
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
    @DisplayName("rescheduling snapshots NET, commission and GROSS using the active policy")
    void rescheduleSnapshotsGrossWithCommission() {
        doctor.setFeeVirtual(new BigDecimal("25000.00"));
        CommissionPolicy twelvePercent = new CommissionPolicy(2L, new BigDecimal("12.00"),
                TestFixtures.user(99L, RoleName.ADMIN));
        when(commissionPolicyRepository.findFirstByActiveTrueOrderByVersionDesc())
                .thenReturn(Optional.of(twelvePercent));
        AvailabilitySlot newSlot = TestFixtures.slot(6L, doctor);
        when(appointmentRepository.findByIdForPartyForUpdate(501L, PATIENT_ID))
                .thenReturn(Optional.of(appointment));
        when(slotRepository.findByIdForUpdate(6L)).thenReturn(Optional.of(newSlot));
        when(appointmentRepository.existsActiveBySlotIdAt(eq(6L), anyList(), any())).thenReturn(false);
        when(appointmentRepository.existsPatientOverlap(eq(PATIENT_ID), anyList(), any(), any()))
                .thenReturn(false);
        when(userRepository.findById(PATIENT_ID)).thenReturn(Optional.of(patient));

        appointmentService.reschedule(PATIENT_ID, 501L,
                new RescheduleAppointmentRequest(6L, ConsultationType.VIRTUAL));

        org.mockito.ArgumentCaptor<Appointment> saved =
                org.mockito.ArgumentCaptor.forClass(Appointment.class);
        verify(appointmentRepository, org.mockito.Mockito.times(2)).save(saved.capture());
        Appointment replacement = saved.getAllValues().get(1);
        assertEquals(0, new BigDecimal("28000.00").compareTo(replacement.getPriceAmount()));
        assertEquals(0, new BigDecimal("25000.00").compareTo(replacement.getDoctorNetAmount()));
        assertEquals(0, new BigDecimal("3000.00").compareTo(replacement.getCommissionAmount()));
        assertEquals(0, new BigDecimal("12.00").compareTo(replacement.getCommissionRate()));
        assertSame(twelvePercent, replacement.getCommissionPolicy());
        assertTrue(replacement.hasFinancialSnapshot());
    }

    @Test
    @DisplayName("rescheduling is rejected when the doctor has no fee for the new session type")
    void rescheduleRejectsMissingFee() {
        doctor.setFeeVirtual(null);
        AvailabilitySlot newSlot = TestFixtures.slot(6L, doctor);
        when(appointmentRepository.findByIdForPartyForUpdate(501L, PATIENT_ID))
                .thenReturn(Optional.of(appointment));
        when(slotRepository.findByIdForUpdate(6L)).thenReturn(Optional.of(newSlot));
        when(appointmentRepository.existsActiveBySlotIdAt(eq(6L), anyList(), any())).thenReturn(false);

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
        when(appointmentRepository.existsActiveBySlotIdAt(eq(6L), anyList(), any())).thenReturn(false);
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
        when(appointmentRepository.existsActiveBySlotIdAt(eq(SLOT_ID), anyList(), any()))
                .thenReturn(false);
        when(appointmentRepository.existsPatientOverlap(eq(PATIENT_ID), anyList(), any(), any()))
                .thenReturn(false);

        BookAppointmentResponse response = appointmentService.book(PATIENT_ID,
                new BookAppointmentRequest(20L, SLOT_ID, null, null, null));

        assertEquals(List.of(), response.reminderIds());
        verifyNoInteractions(reminderService);
    }

    // ------------------------------------------------------------------ lazy payment expiry

    @Test
    @DisplayName("expireIfDue leaves an open payment window untouched")
    void expireIfDueBeforeDeadlineDoesNothing() {
        Appointment pending = pendingPayment(TestFixtures.NOW.plusSeconds(1));

        boolean expired = appointmentService.expireIfDue(pending, TestFixtures.NOW);

        org.junit.jupiter.api.Assertions.assertFalse(expired);
        assertEquals(AppointmentStatus.PENDING_PAYMENT, pending.getStatus());
        verify(appointmentRepository, never()).saveAndFlush(any(Appointment.class));
    }

    @Test
    @DisplayName("expireIfDue expires a hold exactly at and after its deadline")
    void expireIfDueAtAndAfterDeadlineExpires() {
        Appointment atDeadline = pendingPayment(TestFixtures.NOW);
        Appointment afterDeadline = pendingPayment(TestFixtures.NOW.minusSeconds(1));

        assertTrue(appointmentService.expireIfDue(atDeadline, TestFixtures.NOW));
        assertTrue(appointmentService.expireIfDue(afterDeadline, TestFixtures.NOW));

        assertEquals(AppointmentStatus.EXPIRED, atDeadline.getStatus());
        assertEquals(AppointmentStatus.EXPIRED, afterDeadline.getStatus());
        verify(appointmentRepository, org.mockito.Mockito.times(2)).saveAndFlush(any(Appointment.class));
    }

    @Test
    @DisplayName("expireIfDue ignores other statuses and is idempotent")
    void expireIfDueIgnoresOtherStatusesAndRepeatsSafely() {
        Appointment confirmed = TestFixtures.appointment(502L, patient, doctor, slot, null);
        confirmed.setPaymentExpiresAt(TestFixtures.NOW.minusSeconds(1));
        Appointment expired = pendingPayment(TestFixtures.NOW.minusSeconds(1));

        org.junit.jupiter.api.Assertions.assertFalse(
                appointmentService.expireIfDue(confirmed, TestFixtures.NOW));
        assertEquals(AppointmentStatus.CONFIRMED, confirmed.getStatus());

        assertTrue(appointmentService.expireIfDue(expired, TestFixtures.NOW));
        org.junit.jupiter.api.Assertions.assertFalse(
                appointmentService.expireIfDue(expired, TestFixtures.NOW));
        assertEquals(AppointmentStatus.EXPIRED, expired.getStatus());
        verify(appointmentRepository, org.mockito.Mockito.times(1))
                .saveAndFlush(any(Appointment.class));
    }

    @Test
    @DisplayName("booking expires due holds of the slot and patient before the availability checks")
    void bookExpiresDueHoldsBeforeChecks() {
        slot.setStartAt(TestFixtures.NOW.plusSeconds(3 * 86400));
        slot.setEndAt(TestFixtures.NOW.plusSeconds(3 * 86400 + 1800));
        when(userRepository.findById(PATIENT_ID)).thenReturn(Optional.of(patient));
        when(slotRepository.findByIdForUpdate(SLOT_ID)).thenReturn(Optional.of(slot));
        when(appointmentRepository.existsActiveBySlotIdAt(eq(SLOT_ID), anyList(), any()))
                .thenReturn(false);
        when(appointmentRepository.existsPatientOverlap(eq(PATIENT_ID), anyList(), any(), any()))
                .thenReturn(false);

        appointmentService.book(PATIENT_ID,
                new BookAppointmentRequest(20L, SLOT_ID, null, null, null));

        var ordered = inOrder(slotRepository, appointmentExpiryLockService, appointmentRepository);
        ordered.verify(slotRepository).findByIdForUpdate(SLOT_ID);
        ordered.verify(appointmentExpiryLockService).expireDue(SLOT_ID, PATIENT_ID, null,
                TestFixtures.NOW);
        ordered.verify(appointmentRepository).existsActiveBySlotIdAt(eq(SLOT_ID), anyList(),
                eq(TestFixtures.NOW));
    }

    @Test
    @DisplayName("a patient cancels an unpaid hold without any financial record or notification")
    void patientCancelsPendingPaymentWithoutFinancialOrNotification() {
        Appointment pending = pendingPayment(TestFixtures.NOW.plusSeconds(900));
        when(userRepository.findById(PATIENT_ID)).thenReturn(Optional.of(patient));
        when(appointmentRepository.findByIdForPartyForUpdate(501L, PATIENT_ID))
                .thenReturn(Optional.of(pending));

        var response = appointmentService.cancel(PATIENT_ID, 501L,
                new CancelAppointmentRequest("انصراف"));

        assertEquals(AppointmentStatus.CANCELLED, response.status());
        assertEquals(AppointmentStatus.CANCELLED, pending.getStatus());
        assertEquals(TestFixtures.NOW, pending.getCancelledAt());
        assertEquals(PATIENT_ID, pending.getCancelledBy().getId().longValue());
        assertEquals("انصراف", pending.getCancellationReason());
        verify(appointmentRepository).save(pending);
        verifyNoInteractions(cancellationFinancialService, notificationService, reminderService,
                sessionService);
    }

    @Test
    @DisplayName("the doctor cancels an unpaid hold without any financial record or notification")
    void doctorCancelsPendingPaymentWithoutFinancialOrNotification() {
        User doctorUser = TestFixtures.user(DOCTOR_USER_ID, RoleName.DOCTOR);
        Appointment pending = pendingPayment(TestFixtures.NOW.plusSeconds(900));
        when(userRepository.findById(DOCTOR_USER_ID)).thenReturn(Optional.of(doctorUser));
        when(appointmentRepository.findByIdForPartyForUpdate(501L, DOCTOR_USER_ID))
                .thenReturn(Optional.of(pending));

        appointmentService.cancel(DOCTOR_USER_ID, 501L, new CancelAppointmentRequest("reason"));

        assertEquals(AppointmentStatus.CANCELLED, pending.getStatus());
        assertEquals(DOCTOR_USER_ID, pending.getCancelledBy().getId().longValue());
        verifyNoInteractions(cancellationFinancialService, notificationService);
    }

    @Test
    @DisplayName("cancelling a due unpaid hold expires it and rejects with BIZ-004")
    void cancellingDuePendingPaymentExpiresAndRejects() {
        Appointment pending = pendingPayment(TestFixtures.NOW);
        when(userRepository.findById(PATIENT_ID)).thenReturn(Optional.of(patient));
        when(appointmentRepository.findByIdForPartyForUpdate(501L, PATIENT_ID))
                .thenReturn(Optional.of(pending));

        ConflictException exception = assertThrows(ConflictException.class,
                () -> appointmentService.cancel(PATIENT_ID, 501L, new CancelAppointmentRequest(null)));

        assertEquals("BIZ-004", exception.getCode());
        assertEquals("مهلت پرداخت این نوبت تمام شده است", exception.getMessage());
        assertEquals(AppointmentStatus.EXPIRED, pending.getStatus());
        verify(appointmentRepository).saveAndFlush(pending);
        verifyNoInteractions(cancellationFinancialService, notificationService);
    }

    @Test
    @DisplayName("an admin cancels an unpaid hold without any financial record")
    void adminCancelsPendingPaymentWithoutFinancialRecord() {
        User admin = TestFixtures.user(99L, RoleName.ADMIN);
        Appointment pending = pendingPayment(TestFixtures.NOW.plusSeconds(900));
        when(userRepository.findById(99L)).thenReturn(Optional.of(admin));
        when(appointmentRepository.findByIdForUpdate(501L)).thenReturn(Optional.of(pending));

        var response = appointmentService.cancelByAdmin(99L, 501L, "platform reason");

        assertEquals(AppointmentStatus.CANCELLED, response.status());
        assertEquals(99L, pending.getCancelledBy().getId().longValue());
        assertEquals("platform reason", pending.getCancellationReason());
        verifyNoInteractions(cancellationFinancialService, notificationService);
    }

    @Test
    @DisplayName("an admin cancellation trims the reason and records actor, audit and cleanup")
    void adminCancellationRecordsActorAndCleanup() {
        User admin = TestFixtures.user(99L, RoleName.ADMIN);
        when(userRepository.findById(99L)).thenReturn(Optional.of(admin));
        when(appointmentRepository.findByIdForUpdate(501L)).thenReturn(Optional.of(appointment));

        var response = appointmentService.cancelByAdmin(99L, 501L, "  تماس با پشتیبانی  ");

        assertEquals(AppointmentStatus.CANCELLED, response.status());
        assertEquals(99L, appointment.getCancelledBy().getId().longValue());
        assertEquals(TestFixtures.NOW, appointment.getCancelledAt());
        assertEquals("تماس با پشتیبانی", appointment.getCancellationReason());
        verify(cancellationFinancialService).recordCancellation(eq(appointment),
                eq(ir.ArkByte.hamyar.payment.domain.CancellationActor.SYSTEM), eq(admin),
                eq("تماس با پشتیبانی"), eq(TestFixtures.NOW));
        verify(reminderService).cancelAppointmentReminders(appointment);
        verify(sessionService).end(appointment,
                ir.ArkByte.hamyar.appointment.domain.VirtualSessionStatus.CANCELLED);
        verify(auditService).recordActor(99L);
    }

    @Test
    @DisplayName("a blank admin reason is stored as null")
    void blankAdminReasonIsStoredAsNull() {
        User admin = TestFixtures.user(99L, RoleName.ADMIN);
        when(userRepository.findById(99L)).thenReturn(Optional.of(admin));
        when(appointmentRepository.findByIdForUpdate(501L)).thenReturn(Optional.of(appointment));

        appointmentService.cancelByAdmin(99L, 501L, "   ");

        assertNull(appointment.getCancellationReason());
        verify(cancellationFinancialService).recordCancellation(eq(appointment),
                eq(ir.ArkByte.hamyar.payment.domain.CancellationActor.SYSTEM), eq(admin),
                eq((String) null), eq(TestFixtures.NOW));
    }

    @Test
    @DisplayName("an admin cannot cancel appointments in disallowed statuses or after start")
    void adminCannotCancelDisallowedStatuses() {
        User admin = TestFixtures.user(99L, RoleName.ADMIN);
        when(userRepository.findById(99L)).thenReturn(Optional.of(admin));
        when(appointmentRepository.findByIdForUpdate(501L)).thenReturn(Optional.of(appointment));

        for (AppointmentStatus status : new AppointmentStatus[] {AppointmentStatus.CANCELLED,
                AppointmentStatus.COMPLETED, AppointmentStatus.EXPIRED}) {
            appointment.setStatus(status);
            ConflictException exception = assertThrows(ConflictException.class,
                    () -> appointmentService.cancelByAdmin(99L, 501L, "reason"));
            assertEquals("BIZ-004", exception.getCode());
        }

        appointment.setStatus(AppointmentStatus.CONFIRMED);
        appointment.setStartAt(TestFixtures.NOW.minusSeconds(60));
        ConflictException started = assertThrows(ConflictException.class,
                () -> appointmentService.cancelByAdmin(99L, 501L, "reason"));
        assertEquals("BIZ-004", started.getCode());
        verifyNoInteractions(cancellationFinancialService);
    }

    @Test
    @DisplayName("an admin cancelling a due unpaid hold expires it and rejects with BIZ-004")
    void adminCancellingDuePendingPaymentExpiresAndRejects() {
        User admin = TestFixtures.user(99L, RoleName.ADMIN);
        Appointment pending = pendingPayment(TestFixtures.NOW);
        when(userRepository.findById(99L)).thenReturn(Optional.of(admin));
        when(appointmentRepository.findByIdForUpdate(501L)).thenReturn(Optional.of(pending));

        ConflictException exception = assertThrows(ConflictException.class,
                () -> appointmentService.cancelByAdmin(99L, 501L, null));

        assertEquals("BIZ-004", exception.getCode());
        assertEquals("مهلت پرداخت این نوبت تمام شده است", exception.getMessage());
        assertEquals(AppointmentStatus.EXPIRED, pending.getStatus());
        verify(appointmentRepository).saveAndFlush(pending);
        verifyNoInteractions(cancellationFinancialService, notificationService);
    }

    @Test
    @DisplayName("only ADMIN may call the admin cancellation service")
    void nonAdminCannotUseAdminCancellationService() {
        for (RoleName role : new RoleName[] {RoleName.PATIENT, RoleName.DOCTOR}) {
            User actor = TestFixtures.user(98L, role);
            when(userRepository.findById(98L)).thenReturn(Optional.of(actor));
            assertThrows(
                    ir.ArkByte.hamyar.common.exception.ForbiddenOperationException.class,
                    () -> appointmentService.cancelByAdmin(98L, 501L, "reason"));
        }
        verify(appointmentRepository, never()).findByIdForUpdate(501L);
    }

    @Test
    @DisplayName("repeating an admin cancellation is rejected without a second financial record")
    void repeatingAdminCancellationIsRejected() {
        User admin = TestFixtures.user(99L, RoleName.ADMIN);
        when(userRepository.findById(99L)).thenReturn(Optional.of(admin));
        when(appointmentRepository.findByIdForUpdate(501L)).thenReturn(Optional.of(appointment));

        appointmentService.cancelByAdmin(99L, 501L, "first request");
        ConflictException exception = assertThrows(ConflictException.class,
                () -> appointmentService.cancelByAdmin(99L, 501L, "second request"));

        assertEquals("BIZ-004", exception.getCode());
        verify(cancellationFinancialService, times(1)).recordCancellation(eq(appointment),
                eq(ir.ArkByte.hamyar.payment.domain.CancellationActor.SYSTEM), eq(admin),
                eq("first request"), eq(TestFixtures.NOW));
        verify(auditService, times(1)).recordActor(99L);
    }

    @Test
    @DisplayName("rescheduling an expired appointment is rejected with BIZ-004")
    void rescheduleRejectsExpiredAppointment() {
        appointment.setStatus(AppointmentStatus.EXPIRED);
        when(appointmentRepository.findByIdForPartyForUpdate(501L, PATIENT_ID))
                .thenReturn(Optional.of(appointment));

        ConflictException exception = assertThrows(ConflictException.class,
                () -> appointmentService.reschedule(PATIENT_ID, 501L,
                        new RescheduleAppointmentRequest(6L, ConsultationType.VIRTUAL)));

        assertEquals("BIZ-004", exception.getCode());
        assertEquals("مهلت پرداخت این نوبت تمام شده است", exception.getMessage());
        verifyNoInteractions(slotRepository, cancellationFinancialService);
    }

    @Test
    @DisplayName("completing an expired appointment is rejected with BIZ-004")
    void completeRejectsExpiredAppointment() {
        appointment.setStatus(AppointmentStatus.EXPIRED);
        appointment.setStartAt(TestFixtures.NOW.minusSeconds(60));
        when(appointmentRepository.findByIdAndDoctorUserId(501L, DOCTOR_USER_ID))
                .thenReturn(Optional.of(appointment));

        ConflictException exception = assertThrows(ConflictException.class,
                () -> appointmentService.complete(DOCTOR_USER_ID, 501L));

        assertEquals("BIZ-004", exception.getCode());
        assertEquals(AppointmentStatus.EXPIRED, appointment.getStatus());
    }

    // ------------------------------------------------------------------ booking-time Self-hosted room settlement

    @Test
    @DisplayName("Self-hosted VIRTUAL booking settles the room once on the persisted slot")
    void selfHostedVirtualBookingSettlesRoomOnce() {
        enableSelfHosted();
        slot.setMeetingUrl(null);
        stubBookableSlot();

        BookAppointmentResponse response = appointmentService.book(PATIENT_ID,
                new BookAppointmentRequest(20L, SLOT_ID, ConsultationType.VIRTUAL, null, null));

        assertEquals(AppointmentStatus.PENDING_PAYMENT, response.status());
        assertEquals(TestFixtures.NOW.plusSeconds(900), response.paymentExpiresAt());
        assertEquals(List.of(), response.reminderIds());
        verify(selfHostedRoomService, times(1)).roomFor(any(Appointment.class));
        assertTrue(slot.getMeetingUrl().matches(
                "^https://" + SELF_HOSTED_DOMAIN.replace(".", "\\.") + "/jitsi-[0-9a-f]{32}$"),
                slot.getMeetingUrl());
        org.mockito.ArgumentCaptor<Appointment> saved =
                org.mockito.ArgumentCaptor.forClass(Appointment.class);
        verify(appointmentRepository).save(saved.capture());
        assertSame(slot, saved.getValue().getSlot());
        assertEquals(slot.getMeetingUrl(), saved.getValue().getSlot().getMeetingUrl());
        assertEquals(AppointmentStatus.PENDING_PAYMENT, saved.getValue().getStatus());
        assertEquals(TestFixtures.NOW.plusSeconds(900), saved.getValue().getPaymentExpiresAt());
        verifyNoInteractions(sessionService, reminderService, notificationService);
    }

    @Test
    @DisplayName("BOTH booking resolved as VIRTUAL settles a Self-hosted room")
    void selfHostedBothBookingResolvedVirtualSettlesRoom() {
        enableSelfHosted();
        slot.setSessionType(SlotSessionType.BOTH);
        slot.setLocationAddress("Clinic address");
        slot.setMeetingUrl(null);
        stubBookableSlot();

        BookAppointmentResponse response = appointmentService.book(PATIENT_ID,
                new BookAppointmentRequest(20L, SLOT_ID, ConsultationType.VIRTUAL, null, null));

        assertEquals(ConsultationType.VIRTUAL, response.sessionType());
        verify(selfHostedRoomService, times(1)).roomFor(any(Appointment.class));
        assertNotNull(slot.getMeetingUrl());
        assertTrue(slot.getMeetingUrl().startsWith("https://" + SELF_HOSTED_DOMAIN + "/jitsi-"));
    }

    @Test
    @DisplayName("BOTH booking resolved as IN_PERSON skips Self-hosted room settlement")
    void selfHostedBothBookingResolvedInPersonSkipsRoomSettlement() {
        enableSelfHosted();
        slot.setSessionType(SlotSessionType.BOTH);
        slot.setLocationAddress("Clinic address");
        slot.setMeetingUrl(null);
        stubBookableSlot();

        BookAppointmentResponse response = appointmentService.book(PATIENT_ID,
                new BookAppointmentRequest(20L, SLOT_ID, ConsultationType.IN_PERSON, null, null));

        assertEquals(ConsultationType.IN_PERSON, response.sessionType());
        assertNull(slot.getMeetingUrl());
        verifyNoInteractions(selfHostedRoomService);
    }

    @Test
    @DisplayName("JaaS-mode booking does not invoke Self-hosted room settlement")
    void jaasBookingDoesNotInvokeSelfHostedSettlement() {
        jaasProperties.setEnabled(true);
        String storedUrl = slot.getMeetingUrl();
        stubBookableSlot();

        appointmentService.book(PATIENT_ID,
                new BookAppointmentRequest(20L, SLOT_ID, ConsultationType.VIRTUAL, null, null));

        verifyNoInteractions(selfHostedRoomService);
        assertEquals(storedUrl, slot.getMeetingUrl());
    }

    @Test
    @DisplayName("both-disabled booking does not invoke room settlement")
    void bothDisabledBookingDoesNotInvokeRoomSettlement() {
        stubBookableSlot();

        BookAppointmentResponse response = appointmentService.book(PATIENT_ID,
                new BookAppointmentRequest(20L, SLOT_ID, ConsultationType.VIRTUAL, null, null));

        assertEquals(AppointmentStatus.PENDING_PAYMENT, response.status());
        verifyNoInteractions(selfHostedRoomService);
    }

    @Test
    @DisplayName("an existing managed Self-hosted room is reused without another write")
    void existingManagedSelfHostedUrlIsReused() {
        enableSelfHosted();
        slot.setMeetingUrl(SELF_HOSTED_URL);
        stubBookableSlot();

        appointmentService.book(PATIENT_ID,
                new BookAppointmentRequest(20L, SLOT_ID, ConsultationType.VIRTUAL, null, null));

        verify(selfHostedRoomService, times(1)).roomFor(any(Appointment.class));
        assertEquals(SELF_HOSTED_URL, slot.getMeetingUrl());
        verify(slotRepository, never()).save(any(AvailabilitySlot.class));
    }

    @Test
    @DisplayName("Self-hosted booking rejects manual, JaaS and unknown URLs without overwriting them")
    void selfHostedBookingRejectsProtectedUrlsWithoutOverwrite() {
        enableSelfHosted();
        stubBookableSlot();
        String[] storedUrls = {
                "https://clinic.example.test/room/7",
                "https://8x8.vc/test-app/hamyar-4f4910c3a94b4f6e8d1f0b2c3d4e5f60",
                "https://other.example.test/jitsi-4f4910c3a94b4f6e8d1f0b2c3d4e5f60"
        };
        for (String stored : storedUrls) {
            slot.setMeetingUrl(stored);

            ConflictException failure = assertThrows(ConflictException.class,
                    () -> appointmentService.book(PATIENT_ID, new BookAppointmentRequest(
                            20L, SLOT_ID, ConsultationType.VIRTUAL, null, null)), stored);

            assertEquals("BIZ-004", failure.getCode(), stored);
            assertEquals(409, failure.getStatus().value(), stored);
            assertFalse(failure.getMessage().contains(stored), stored);
            assertEquals(stored, slot.getMeetingUrl(), stored);
        }
        verify(selfHostedRoomService, times(3)).roomFor(any(Appointment.class));
        verify(appointmentRepository, never()).save(any(Appointment.class));
        verify(slotRepository, never()).save(any(AvailabilitySlot.class));
        verifyNoInteractions(auditService);
    }

    @Test
    @DisplayName("room settlement failure prevents appointment persistence and audit")
    void roomSettlementFailurePreventsAppointmentPersistence() {
        enableSelfHosted();
        slot.setMeetingUrl("https://clinic.example.test/room/7");
        stubBookableSlot();

        ConflictException failure = assertThrows(ConflictException.class,
                () -> appointmentService.book(PATIENT_ID, new BookAppointmentRequest(
                        20L, SLOT_ID, ConsultationType.VIRTUAL, null, null)));

        assertEquals("BIZ-004", failure.getCode());
        verify(selfHostedRoomService, times(1)).roomFor(any(Appointment.class));
        verify(appointmentRepository, never()).save(any(Appointment.class));
        verifyNoInteractions(auditService, sessionService, reminderService, notificationService);
        assertEquals("https://clinic.example.test/room/7", slot.getMeetingUrl());
    }

    @Test
    @DisplayName("a duplicate booking does not create a second Self-hosted room")
    void duplicateBookingDoesNotCreateMultipleRooms() {
        enableSelfHosted();
        slot.setMeetingUrl(null);
        slot.setStartAt(TestFixtures.NOW.plusSeconds(3 * 86400));
        slot.setEndAt(TestFixtures.NOW.plusSeconds(3 * 86400 + 1800));
        when(userRepository.findById(PATIENT_ID)).thenReturn(Optional.of(patient));
        when(slotRepository.findByIdForUpdate(SLOT_ID)).thenReturn(Optional.of(slot));
        when(appointmentRepository.existsActiveBySlotIdAt(eq(SLOT_ID), anyList(), any()))
                .thenReturn(false, true);
        when(appointmentRepository.existsPatientOverlap(eq(PATIENT_ID), anyList(), any(), any()))
                .thenReturn(false);

        appointmentService.book(PATIENT_ID,
                new BookAppointmentRequest(20L, SLOT_ID, ConsultationType.VIRTUAL, null, null));
        String settledUrl = slot.getMeetingUrl();
        ConflictException failure = assertThrows(ConflictException.class,
                () -> appointmentService.book(PATIENT_ID, new BookAppointmentRequest(
                        20L, SLOT_ID, ConsultationType.VIRTUAL, null, null)));

        assertEquals("BIZ-002", failure.getCode());
        verify(selfHostedRoomService, times(1)).roomFor(any(Appointment.class));
        verify(appointmentRepository, times(1)).save(any(Appointment.class));
        assertEquals(settledUrl, slot.getMeetingUrl());
    }

    private void enableSelfHosted() {
        selfHostedProperties.setEnabled(true);
        selfHostedProperties.setDomain(SELF_HOSTED_DOMAIN);
        selfHostedProperties.setAppId("hamyar");
        selfHostedProperties.setAppSecret(SELF_HOSTED_SECRET);
    }

    private void stubBookableSlot() {
        slot.setStartAt(TestFixtures.NOW.plusSeconds(3 * 86400));
        slot.setEndAt(TestFixtures.NOW.plusSeconds(3 * 86400 + 1800));
        when(userRepository.findById(PATIENT_ID)).thenReturn(Optional.of(patient));
        when(slotRepository.findByIdForUpdate(SLOT_ID)).thenReturn(Optional.of(slot));
        when(appointmentRepository.existsActiveBySlotIdAt(eq(SLOT_ID), anyList(), any()))
                .thenReturn(false);
        when(appointmentRepository.existsPatientOverlap(eq(PATIENT_ID), anyList(), any(), any()))
                .thenReturn(false);
    }

    private Appointment pendingPayment(Instant expiresAt) {
        Appointment pending = TestFixtures.appointment(501L, patient, doctor, slot, null);
        pending.setStatus(AppointmentStatus.PENDING_PAYMENT);
        pending.setPaymentExpiresAt(expiresAt);
        return pending;
    }
}
