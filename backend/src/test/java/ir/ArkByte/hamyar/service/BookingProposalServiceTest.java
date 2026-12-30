package ir.ArkByte.hamyar.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import ir.ArkByte.hamyar.appointment.api.dto.BookAppointmentRequest;
import ir.ArkByte.hamyar.appointment.api.dto.BookAppointmentResponse;
import ir.ArkByte.hamyar.appointment.api.dto.ConfirmBookingProposalRequest;
import ir.ArkByte.hamyar.appointment.api.dto.VoiceBookingResponse;
import ir.ArkByte.hamyar.appointment.domain.Appointment;
import ir.ArkByte.hamyar.appointment.domain.AppointmentStatus;
import ir.ArkByte.hamyar.appointment.domain.BookingProposal;
import ir.ArkByte.hamyar.appointment.domain.BookingProposalStatus;
import ir.ArkByte.hamyar.appointment.domain.ConsultationType;
import ir.ArkByte.hamyar.appointment.mapper.AppointmentMapper;
import ir.ArkByte.hamyar.appointment.repository.AppointmentRepository;
import ir.ArkByte.hamyar.appointment.repository.BookingProposalRepository;
import ir.ArkByte.hamyar.appointment.service.AppointmentExpiryLockService;
import ir.ArkByte.hamyar.appointment.service.AppointmentService;
import ir.ArkByte.hamyar.appointment.service.BookingProposalService;
import ir.ArkByte.hamyar.appointment.service.VoiceIntentParser;
import ir.ArkByte.hamyar.assessment.domain.AiAssessment;
import ir.ArkByte.hamyar.common.exception.ConflictException;
import ir.ArkByte.hamyar.common.exception.FieldValidationException;
import ir.ArkByte.hamyar.common.exception.ResourceNotFoundException;
import ir.ArkByte.hamyar.common.integration.SpeechToTextClient;
import ir.ArkByte.hamyar.doctor.domain.AvailabilitySlot;
import ir.ArkByte.hamyar.doctor.domain.Doctor;
import ir.ArkByte.hamyar.doctor.domain.SlotSessionType;
import ir.ArkByte.hamyar.doctor.domain.Specialty;
import ir.ArkByte.hamyar.doctor.repository.AvailabilitySlotRepository;
import ir.ArkByte.hamyar.doctor.repository.DoctorRepository;
import ir.ArkByte.hamyar.doctor.repository.SpecialtyRepository;
import ir.ArkByte.hamyar.doctor.service.SpecialtyResolver;
import ir.ArkByte.hamyar.support.TestFixtures;
import ir.ArkByte.hamyar.user.domain.RoleName;
import ir.ArkByte.hamyar.user.domain.User;
import ir.ArkByte.hamyar.user.repository.UserRepository;

/** Confirmation rules of {@link BookingProposalService}: never book before explicit confirm. */
@ExtendWith(MockitoExtension.class)
class BookingProposalServiceTest {

    private static final long PATIENT_ID = 10L;
    private static final long PROPOSAL_ID = 50L;
    private static final long DOCTOR_ID = 20L;
    private static final long SLOT_ID = 30L;
    private static final long ASSESSMENT_ID = 40L;
    private static final Instant NOW = Instant.parse("2026-11-11T09:00:00Z");
    private static final Clock CLOCK = Clock.fixed(NOW, ZoneOffset.UTC);
    private static final ZoneId ZONE = ZoneId.of("Asia/Tehran");

    @Mock private BookingProposalRepository proposalRepository;
    @Mock private AppointmentRepository appointmentRepository;
    @Mock private AppointmentExpiryLockService appointmentExpiryLockService;
    @Mock private AvailabilitySlotRepository slotRepository;
    @Mock private DoctorRepository doctorRepository;
    @Mock private SpecialtyRepository specialtyRepository;
    @Mock private UserRepository userRepository;
    @Mock private AppointmentMapper appointmentMapper;
    @Mock private AppointmentService appointmentService;
    @Mock private VoiceIntentParser intentParser;
    @Mock private SpeechToTextClient speechToTextClient;

    private BookingProposalService service;
    private User patient;
    private Doctor doctor;
    private AvailabilitySlot slot;
    private AiAssessment assessment;
    private BookingProposal proposal;

    @BeforeEach
    void setUp() {
        service = new BookingProposalService(proposalRepository, appointmentRepository,
                appointmentExpiryLockService, slotRepository, doctorRepository, specialtyRepository,
                new SpecialtyResolver(specialtyRepository), userRepository,
                appointmentMapper, appointmentService, intentParser,
                speechToTextClient, CLOCK, ZONE);

        patient = TestFixtures.user(PATIENT_ID, RoleName.PATIENT);
        User doctorUser = TestFixtures.user(DOCTOR_ID, RoleName.DOCTOR);
        Specialty specialty = TestFixtures.specialty(3, "Cardiology");
        doctor = TestFixtures.doctor(DOCTOR_ID, doctorUser, specialty);
        slot = TestFixtures.slot(SLOT_ID, doctor);
        assessment = TestFixtures.assessment(ASSESSMENT_ID, patient, specialty);
        proposal = TestFixtures.proposal(PROPOSAL_ID, patient, specialty, doctor, slot, assessment);
        lenient().when(slotRepository.findByIdForUpdate(SLOT_ID)).thenReturn(Optional.of(slot));
    }

    @Test
    @DisplayName("creating a text proposal persists a draft and creates no appointment")
    void createFromTextDoesNotBookBeforeConfirmation() {
        String text = "یه نوبت قلبی می‌خوام";
        when(userRepository.findById(PATIENT_ID)).thenReturn(Optional.of(patient));
        when(intentParser.parse(text, NOW, ZONE)).thenReturn(VoiceIntentParser.Intent.empty());
        when(appointmentMapper.toNewProposal(patient, text)).thenReturn(proposal);
        when(proposalRepository.save(proposal)).thenReturn(proposal);
        when(appointmentMapper.toVoiceBooking(eq(text), eq(proposal)))
                .thenReturn(new VoiceBookingResponse(text, null));

        VoiceBookingResponse response = service.createFromText(PATIENT_ID, new ir.ArkByte.hamyar.appointment.api.dto.VoiceBookingRequest(text));

        assertNotNull(response);
        assertEquals(BookingProposalStatus.DRAFT, proposal.getStatus());
        assertNull(proposal.getAppointment());
        verify(appointmentService, never()).book(any(), any());
        verify(appointmentRepository, never()).save(any());
    }

    @Test
    @DisplayName("confirmation calls AppointmentService.book once with the proposal values")
    void confirmCallsExistingBookingServiceWithExactRequest() {
        when(proposalRepository.findByIdAndUserId(PROPOSAL_ID, PATIENT_ID))
                .thenReturn(Optional.of(proposal));
        when(appointmentRepository.existsActiveBySlotIdAt(eq(SLOT_ID), any(), any())).thenReturn(false);

        BookAppointmentResponse booked = new BookAppointmentResponse(501L,
                AppointmentStatus.PENDING_PAYMENT, ConsultationType.VIRTUAL, null,
                slot.getStartAt(), slot.getEndAt(), true, null, List.of(),
                new BigDecimal("400000"), "IRT", NOW.plusSeconds(900));
        when(appointmentService.book(eq(PATIENT_ID), any(BookAppointmentRequest.class)))
                .thenReturn(booked);
        Appointment appointment = TestFixtures.appointment(501L, patient, doctor, slot, assessment);
        when(appointmentRepository.findById(501L)).thenReturn(Optional.of(appointment));

        BookAppointmentResponse result = service.confirm(PATIENT_ID, PROPOSAL_ID,
                new ConfirmBookingProposalRequest(true));

        assertSame(booked, result);
        assertEquals(AppointmentStatus.PENDING_PAYMENT, result.status());
        ArgumentCaptor<BookAppointmentRequest> requestCaptor =
                ArgumentCaptor.forClass(BookAppointmentRequest.class);
        verify(appointmentService, times(1)).book(eq(PATIENT_ID), requestCaptor.capture());
        BookAppointmentRequest request = requestCaptor.getValue();
        assertEquals(DOCTOR_ID, request.doctorId());
        assertEquals(SLOT_ID, request.slotId());
        assertEquals(ConsultationType.VIRTUAL, request.sessionType());
        assertEquals(ASSESSMENT_ID, request.assessmentId());
        assertEquals(Boolean.TRUE, request.shareSummaryWithDoctor());

        assertEquals(BookingProposalStatus.CONFIRMED, proposal.getStatus());
        assertSame(appointment, proposal.getAppointment());
        verify(proposalRepository).save(proposal);
        verify(slotRepository, never()).save(any());
    }

    @Test
    @DisplayName("a slot taken before confirmation fails without booking or marking the proposal")
    void takenSlotLeavesProposalDraftWithoutBooking() {
        when(proposalRepository.findByIdAndUserId(PROPOSAL_ID, PATIENT_ID))
                .thenReturn(Optional.of(proposal));
        when(appointmentRepository.existsActiveBySlotIdAt(eq(SLOT_ID), any(), any())).thenReturn(true);

        assertThrows(ConflictException.class,
                () -> service.confirm(PATIENT_ID, PROPOSAL_ID, new ConfirmBookingProposalRequest(true)));

        assertEquals(BookingProposalStatus.DRAFT, proposal.getStatus());
        assertNull(proposal.getAppointment());
        verify(appointmentService, never()).book(any(), any());
        verify(proposalRepository, never()).save(any());
    }

    @Test
    @DisplayName("confirmation does not settle a room itself and propagates booking settlement failure")
    void confirmationUsesOnlyBookingServiceForRoomSettlement() {
        when(proposalRepository.findByIdAndUserId(PROPOSAL_ID, PATIENT_ID))
                .thenReturn(Optional.of(proposal));
        when(appointmentRepository.existsActiveBySlotIdAt(eq(SLOT_ID), any(), any())).thenReturn(false);
        when(appointmentService.book(eq(PATIENT_ID), any(BookAppointmentRequest.class)))
                .thenThrow(ConflictException.invalidState("managed room URL conflict"));

        ConflictException failure = assertThrows(ConflictException.class,
                () -> service.confirm(PATIENT_ID, PROPOSAL_ID, new ConfirmBookingProposalRequest(true)));

        assertEquals("BIZ-004", failure.getCode());
        assertEquals(BookingProposalStatus.DRAFT, proposal.getStatus());
        assertNull(proposal.getAppointment());
        verify(appointmentService, times(1)).book(eq(PATIENT_ID), any(BookAppointmentRequest.class));
        verify(slotRepository, never()).save(any());
        verify(proposalRepository, never()).save(any());
    }

    @Test
    @DisplayName("a failed booking call leaves the proposal DRAFT and does not mark it confirmed")
    void failedBookingDoesNotMarkProposalConfirmed() {
        when(proposalRepository.findByIdAndUserId(PROPOSAL_ID, PATIENT_ID))
                .thenReturn(Optional.of(proposal));
        when(appointmentRepository.existsActiveBySlotIdAt(eq(SLOT_ID), any(), any())).thenReturn(false);
        when(appointmentService.book(eq(PATIENT_ID), any(BookAppointmentRequest.class)))
                .thenThrow(ConflictException.overlap("overlapping appointment"));

        assertThrows(ConflictException.class,
                () -> service.confirm(PATIENT_ID, PROPOSAL_ID, new ConfirmBookingProposalRequest(false)));

        assertEquals(BookingProposalStatus.DRAFT, proposal.getStatus());
        assertNull(proposal.getAppointment());
        verify(appointmentService, times(1)).book(eq(PATIENT_ID), any(BookAppointmentRequest.class));
        verify(proposalRepository, never()).save(any());
    }

    @Test
    @DisplayName("a missing doctor fee fails confirmation through book without marking the proposal")
    void missingFeesLeaveProposalDraftWithoutBooking() {
        when(proposalRepository.findByIdAndUserId(PROPOSAL_ID, PATIENT_ID))
                .thenReturn(Optional.of(proposal));
        when(appointmentRepository.existsActiveBySlotIdAt(eq(SLOT_ID), any(), any())).thenReturn(false);
        when(appointmentService.book(eq(PATIENT_ID), any(BookAppointmentRequest.class)))
                .thenThrow(new FieldValidationException("sessionType",
                        "پزشک برای این نوع جلسه تعرفه‌ای تعیین نکرده است"));

        assertThrows(FieldValidationException.class,
                () -> service.confirm(PATIENT_ID, PROPOSAL_ID, new ConfirmBookingProposalRequest(true)));

        assertEquals(BookingProposalStatus.DRAFT, proposal.getStatus());
        assertNull(proposal.getAppointment());
        verify(appointmentService, times(1)).book(eq(PATIENT_ID), any(BookAppointmentRequest.class));
        verify(proposalRepository, never()).save(any());
    }

    @Test
    @DisplayName("repeated confirmation does not create a duplicate booking")
    void repeatedConfirmationDoesNotBookTwice() {
        when(proposalRepository.findByIdAndUserId(PROPOSAL_ID, PATIENT_ID))
                .thenReturn(Optional.of(proposal));
        when(appointmentRepository.existsActiveBySlotIdAt(eq(SLOT_ID), any(), any())).thenReturn(false);
        BookAppointmentResponse booked = new BookAppointmentResponse(501L,
                AppointmentStatus.PENDING_PAYMENT, ConsultationType.VIRTUAL, null,
                slot.getStartAt(), slot.getEndAt(), true, null, List.of(),
                new BigDecimal("400000"), "IRT", NOW.plusSeconds(900));
        when(appointmentService.book(eq(PATIENT_ID), any(BookAppointmentRequest.class)))
                .thenReturn(booked);
        Appointment appointment = TestFixtures.appointment(501L, patient, doctor, slot, assessment);
        when(appointmentRepository.findById(501L)).thenReturn(Optional.of(appointment));

        service.confirm(PATIENT_ID, PROPOSAL_ID, new ConfirmBookingProposalRequest(true));
        assertThrows(ConflictException.class,
                () -> service.confirm(PATIENT_ID, PROPOSAL_ID, new ConfirmBookingProposalRequest(true)));

        assertEquals(BookingProposalStatus.CONFIRMED, proposal.getStatus());
        assertSame(appointment, proposal.getAppointment());
        verify(appointmentService, times(1)).book(eq(PATIENT_ID), any(BookAppointmentRequest.class));
    }

    @Test
    @DisplayName("confirmation expires due holds of the slot and patient before the slot check")
    void confirmExpiresDueHoldsBeforeSlotCheck() {
        when(proposalRepository.findByIdAndUserId(PROPOSAL_ID, PATIENT_ID))
                .thenReturn(Optional.of(proposal));
        when(appointmentRepository.existsActiveBySlotIdAt(eq(SLOT_ID), any(), any())).thenReturn(true);

        assertThrows(ConflictException.class,
                () -> service.confirm(PATIENT_ID, PROPOSAL_ID, new ConfirmBookingProposalRequest(true)));

        verify(slotRepository).findByIdForUpdate(SLOT_ID);
        verify(appointmentExpiryLockService).expireDue(SLOT_ID, PATIENT_ID, null, NOW);
        verify(appointmentService, never()).book(any(), any());
    }

    @Test
    @DisplayName("confirmation locks the target slot before any expiry update or booking call")
    void confirmLocksTargetSlotBeforeExpiryAndBooking() {
        when(proposalRepository.findByIdAndUserId(PROPOSAL_ID, PATIENT_ID))
                .thenReturn(Optional.of(proposal));
        when(appointmentRepository.existsActiveBySlotIdAt(eq(SLOT_ID), any(), any())).thenReturn(false);
        BookAppointmentResponse booked = new BookAppointmentResponse(501L,
                AppointmentStatus.PENDING_PAYMENT, ConsultationType.VIRTUAL, null,
                slot.getStartAt(), slot.getEndAt(), true, null, List.of(),
                new BigDecimal("400000"), "IRT", NOW.plusSeconds(900));
        when(appointmentService.book(eq(PATIENT_ID), any(BookAppointmentRequest.class)))
                .thenReturn(booked);
        Appointment appointment = TestFixtures.appointment(501L, patient, doctor, slot, assessment);
        when(appointmentRepository.findById(501L)).thenReturn(Optional.of(appointment));

        service.confirm(PATIENT_ID, PROPOSAL_ID, new ConfirmBookingProposalRequest(true));

        var order = inOrder(slotRepository, appointmentExpiryLockService, appointmentRepository,
                appointmentService);
        order.verify(slotRepository).findByIdForUpdate(SLOT_ID);
        order.verify(appointmentExpiryLockService).expireDue(SLOT_ID, PATIENT_ID, null, NOW);
        order.verify(appointmentRepository).existsActiveBySlotIdAt(eq(SLOT_ID), any(), eq(NOW));
        order.verify(appointmentService).book(eq(PATIENT_ID), any(BookAppointmentRequest.class));
    }

    @Test
    @DisplayName("confirmation derives validation and booking from the freshly locked slot")
    void confirmUsesLockedSlotForValidationAndBooking() {
        proposal.setSessionType(null);
        slot.setSessionType(SlotSessionType.VIRTUAL);
        AvailabilitySlot freshSlot = TestFixtures.slot(SLOT_ID, doctor);
        freshSlot.setSessionType(SlotSessionType.IN_PERSON);
        freshSlot.setLocationAddress("Clinic address");
        when(slotRepository.findByIdForUpdate(SLOT_ID)).thenReturn(Optional.of(freshSlot));
        when(proposalRepository.findByIdAndUserId(PROPOSAL_ID, PATIENT_ID))
                .thenReturn(Optional.of(proposal));
        when(appointmentRepository.existsActiveBySlotIdAt(eq(SLOT_ID), any(), any())).thenReturn(false);
        BookAppointmentResponse booked = new BookAppointmentResponse(501L,
                AppointmentStatus.PENDING_PAYMENT, ConsultationType.IN_PERSON, null,
                freshSlot.getStartAt(), freshSlot.getEndAt(), true, null, List.of(),
                new BigDecimal("400000"), "IRT", NOW.plusSeconds(900));
        when(appointmentService.book(eq(PATIENT_ID), any(BookAppointmentRequest.class)))
                .thenReturn(booked);
        Appointment appointment = TestFixtures.appointment(501L, patient, doctor, freshSlot, assessment);
        when(appointmentRepository.findById(501L)).thenReturn(Optional.of(appointment));

        BookAppointmentResponse result = service.confirm(PATIENT_ID, PROPOSAL_ID,
                new ConfirmBookingProposalRequest(true));

        assertSame(booked, result);
        ArgumentCaptor<BookAppointmentRequest> captor =
                ArgumentCaptor.forClass(BookAppointmentRequest.class);
        verify(appointmentService).book(eq(PATIENT_ID), captor.capture());
        assertEquals(SLOT_ID, captor.getValue().slotId());
        assertEquals(ConsultationType.IN_PERSON, captor.getValue().sessionType());
        assertSame(freshSlot, proposal.getAppointment().getSlot());
        assertEquals(BookingProposalStatus.CONFIRMED, proposal.getStatus());
    }

    @Test
    @DisplayName("a missing locked target slot keeps the booking not-found error without expiry or booking")
    void missingLockedSlotIsNotFoundWithoutExpiryOrBooking() {
        when(proposalRepository.findByIdAndUserId(PROPOSAL_ID, PATIENT_ID))
                .thenReturn(Optional.of(proposal));
        when(slotRepository.findByIdForUpdate(SLOT_ID)).thenReturn(Optional.empty());

        ResourceNotFoundException exception = assertThrows(ResourceNotFoundException.class,
                () -> service.confirm(PATIENT_ID, PROPOSAL_ID, new ConfirmBookingProposalRequest(true)));

        assertEquals("بازه انتخاب‌شده یافت نشد", exception.getMessage());
        assertEquals(BookingProposalStatus.DRAFT, proposal.getStatus());
        assertNull(proposal.getAppointment());
        verify(appointmentExpiryLockService, never()).expireDue(any(), any(), any(), any());
        verify(appointmentRepository, never()).existsActiveBySlotIdAt(any(), any(), any());
        verify(appointmentService, never()).book(any(), any());
        verify(proposalRepository, never()).save(any());
    }

    @Test
    @DisplayName("an unavailable locked target slot is rejected before expiry, booking, or proposal change")
    void unavailableLockedSlotIsRejectedWithoutBooking() {
        when(proposalRepository.findByIdAndUserId(PROPOSAL_ID, PATIENT_ID))
                .thenReturn(Optional.of(proposal));
        when(appointmentRepository.existsActiveBySlotIdAt(eq(SLOT_ID), any(), any())).thenReturn(true);

        ConflictException failure = assertThrows(ConflictException.class,
                () -> service.confirm(PATIENT_ID, PROPOSAL_ID, new ConfirmBookingProposalRequest(true)));

        assertEquals("BIZ-002", failure.getCode());
        assertEquals(BookingProposalStatus.DRAFT, proposal.getStatus());
        assertNull(proposal.getAppointment());
        verify(slotRepository).findByIdForUpdate(SLOT_ID);
        verify(appointmentService, never()).book(any(), any());
        verify(proposalRepository, never()).save(any());
    }

    @Test
    @DisplayName("confirmation keeps proposal ownership and status checks before locking the slot")
    void nonDraftOrForeignProposalIsRejectedBeforeSlotLock() {
        when(proposalRepository.findByIdAndUserId(PROPOSAL_ID, PATIENT_ID))
                .thenReturn(Optional.empty());

        assertThrows(ResourceNotFoundException.class,
                () -> service.confirm(PATIENT_ID, PROPOSAL_ID, new ConfirmBookingProposalRequest(true)));

        proposal.setStatus(BookingProposalStatus.CONFIRMED);
        when(proposalRepository.findByIdAndUserId(PROPOSAL_ID, PATIENT_ID))
                .thenReturn(Optional.of(proposal));

        assertThrows(ConflictException.class,
                () -> service.confirm(PATIENT_ID, PROPOSAL_ID, new ConfirmBookingProposalRequest(true)));

        verify(slotRepository, never()).findByIdForUpdate(any());
        verify(appointmentExpiryLockService, never()).expireDue(any(), any(), any(), any());
        verify(appointmentService, never()).book(any(), any());
        verify(proposalRepository, never()).save(any());
    }

    @Test
    @DisplayName("a proposal without a doctor or slot keeps the existing validation failure")
    void missingDoctorOrSlotKeepsValidationFailure() {
        proposal.setSlot(null);
        when(proposalRepository.findByIdAndUserId(PROPOSAL_ID, PATIENT_ID))
                .thenReturn(Optional.of(proposal));

        assertThrows(ir.ArkByte.hamyar.common.exception.BusinessRuleViolationException.class,
                () -> service.confirm(PATIENT_ID, PROPOSAL_ID, new ConfirmBookingProposalRequest(true)));

        verify(slotRepository, never()).findByIdForUpdate(any());
        verify(appointmentExpiryLockService, never()).expireDue(any(), any(), any(), any());
        verify(appointmentService, never()).book(any(), any());
    }
}
