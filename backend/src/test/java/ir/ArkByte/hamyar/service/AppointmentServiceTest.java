package ir.ArkByte.hamyar.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Clock;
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
import ir.ArkByte.hamyar.appointment.api.dto.CancelAppointmentRequest;
import ir.ArkByte.hamyar.appointment.api.dto.RescheduleAppointmentRequest;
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
import ir.ArkByte.hamyar.common.exception.ResourceNotFoundException;
import ir.ArkByte.hamyar.doctor.domain.AvailabilitySlot;
import ir.ArkByte.hamyar.doctor.domain.Doctor;
import ir.ArkByte.hamyar.doctor.domain.DoctorVerificationStatus;
import ir.ArkByte.hamyar.doctor.domain.Specialty;
import ir.ArkByte.hamyar.doctor.mapper.DoctorMapper;
import ir.ArkByte.hamyar.doctor.repository.AvailabilitySlotRepository;
import ir.ArkByte.hamyar.doctor.repository.DoctorRepository;
import ir.ArkByte.hamyar.doctor.service.MeetingUrlGenerator;
import ir.ArkByte.hamyar.notification.service.FamilyNotificationService;
import ir.ArkByte.hamyar.notification.service.NotificationService;
import ir.ArkByte.hamyar.reminder.domain.Reminder;
import ir.ArkByte.hamyar.reminder.domain.ReminderSource;
import ir.ArkByte.hamyar.reminder.mapper.ReminderMapper;
import ir.ArkByte.hamyar.reminder.repository.ReminderRepository;
import ir.ArkByte.hamyar.support.TestFixtures;
import ir.ArkByte.hamyar.user.domain.RoleName;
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
    @Mock private ReminderRepository reminderRepository;
    @Mock private NotificationService notificationService;
    @Mock private FamilyNotificationService familyNotificationService;
    @Mock private SessionService sessionService;
    @Mock private AuditService auditService;

    private AppointmentService appointmentService;
    private User patient;
    private Doctor doctor;
    private AvailabilitySlot slot;
    private Appointment appointment;

    @BeforeEach
    void setUp() {
        appointmentService = new AppointmentService(appointmentRepository, slotRepository,
                doctorRepository, userRepository, assessmentRepository, reminderRepository,
                new AppointmentMapper(new DoctorMapper()), new ReminderMapper(),
                new MeetingUrlGenerator(), notificationService, familyNotificationService,
                sessionService, auditService,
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
        lenient().when(reminderRepository.save(any(Reminder.class)))
                .thenAnswer(call -> call.getArgument(0));
    }

    @Test
    @DisplayName("booking a free future slot confirms it and creates the appointment reminders")
    void bookingSucceeds() {
        // far enough ahead that both default offsets (1440 and 60 minutes) still lie in the future
        slot.setStartAt(TestFixtures.NOW.plusSeconds(3 * 86400));
        slot.setEndAt(TestFixtures.NOW.plusSeconds(3 * 86400 + 1800));
        when(userRepository.findById(PATIENT_ID)).thenReturn(Optional.of(patient));
        when(slotRepository.findByIdForUpdate(SLOT_ID)).thenReturn(Optional.of(slot));
        when(appointmentRepository.existsBySlotIdAndStatusIn(eq(SLOT_ID), anyList()))
                .thenReturn(false);
        when(appointmentRepository.existsPatientOverlap(eq(PATIENT_ID), anyList(), any(), any()))
                .thenReturn(false);

        BookAppointmentResponse response = appointmentService.book(PATIENT_ID,
                new BookAppointmentRequest(20L, SLOT_ID, null, null, null, true, null));

        assertEquals(AppointmentStatus.CONFIRMED, response.status());
        assertEquals(ConsultationType.VIRTUAL, response.sessionType());
        assertEquals(20L, response.doctor().id().longValue());
        verify(sessionService).openIfVirtual(any(Appointment.class));

        ArgumentCaptor<Reminder> reminders = ArgumentCaptor.forClass(Reminder.class);
        verify(reminderRepository, org.mockito.Mockito.times(2)).save(reminders.capture());
        assertTrue(reminders.getAllValues().stream()
                .allMatch(reminder -> reminder.getSource() == ReminderSource.APPOINTMENT));
        assertTrue(reminders.getAllValues().stream().allMatch(Reminder::isNotifyFamily));
    }

    @Test
    @DisplayName("a slot with an active appointment is reported as taken")
    void alreadyBookedSlotIsRejected() {
        when(userRepository.findById(PATIENT_ID)).thenReturn(Optional.of(patient));
        when(slotRepository.findByIdForUpdate(SLOT_ID)).thenReturn(Optional.of(slot));
        when(appointmentRepository.existsBySlotIdAndStatusIn(eq(SLOT_ID), anyList()))
                .thenReturn(true);

        assertThrows(ConflictException.class, () -> appointmentService.book(PATIENT_ID,
                new BookAppointmentRequest(20L, SLOT_ID, ConsultationType.VIRTUAL, null, null,
                        null, null)));
        verify(appointmentRepository, never()).save(any(Appointment.class));
    }

    @Test
    @DisplayName("a slot of another doctor cannot be booked through this doctor id")
    void slotMustBelongToTheRequestedDoctor() {
        when(userRepository.findById(PATIENT_ID)).thenReturn(Optional.of(patient));
        when(slotRepository.findByIdForUpdate(SLOT_ID)).thenReturn(Optional.of(slot));

        assertThrows(BusinessRuleViolationException.class, () -> appointmentService.book(PATIENT_ID,
                new BookAppointmentRequest(99L, SLOT_ID, ConsultationType.VIRTUAL, null, null,
                        null, null)));
    }

    @Test
    @DisplayName("a missing slot is reported as not found")
    void missingSlotIsNotFound() {
        when(userRepository.findById(PATIENT_ID)).thenReturn(Optional.of(patient));
        when(slotRepository.findByIdForUpdate(SLOT_ID)).thenReturn(Optional.empty());

        assertThrows(ResourceNotFoundException.class, () -> appointmentService.book(PATIENT_ID,
                new BookAppointmentRequest(20L, SLOT_ID, ConsultationType.VIRTUAL, null, null,
                        null, null)));
    }

    @Test
    @DisplayName("cancelling records the actor and releases the generated room")
    void cancellationSucceeds() {
        when(appointmentRepository.findByIdForParty(501L, PATIENT_ID))
                .thenReturn(Optional.of(appointment));
        when(userRepository.findById(PATIENT_ID)).thenReturn(Optional.of(patient));
        when(reminderRepository.findByAppointmentIdAndSource(501L, ReminderSource.APPOINTMENT))
                .thenReturn(List.of(TestFixtures.reminder(61L, patient)));
        when(slotRepository.save(any(AvailabilitySlot.class)))
                .thenAnswer(call -> call.getArgument(0));

        appointmentService.cancel(PATIENT_ID, 501L, new CancelAppointmentRequest("سفر"));

        assertEquals(AppointmentStatus.CANCELLED, appointment.getStatus());
        assertEquals("سفر", appointment.getCancellationReason());
        assertEquals(PATIENT_ID, appointment.getCancelledBy().getId().longValue());
        assertNotNull(appointment.getCancelledAt());
        assertTrue(!new MeetingUrlGenerator().isGenerated(slot.getMeetingUrl())
                || slot.getMeetingUrl().startsWith("https://meet.jit.si/hamyar-"));
    }

    @Test
    @DisplayName("an appointment that already started cannot be cancelled")
    void startedAppointmentCannotBeCancelled() {
        appointment.setStartAt(TestFixtures.NOW.minusSeconds(60));
        appointment.setEndAt(TestFixtures.NOW.plusSeconds(60));
        when(appointmentRepository.findByIdForParty(501L, PATIENT_ID))
                .thenReturn(Optional.of(appointment));

        assertThrows(ConflictException.class,
                () -> appointmentService.cancel(PATIENT_ID, 501L, new CancelAppointmentRequest(null)));
    }

    @Test
    @DisplayName("a stranger cannot cancel an appointment")
    void nonPartyCannotCancel() {
        when(appointmentRepository.findByIdForParty(501L, 77L)).thenReturn(Optional.empty());

        assertThrows(ResourceNotFoundException.class,
                () -> appointmentService.cancel(77L, 501L, new CancelAppointmentRequest(null)));
    }

    @Test
    @DisplayName("rescheduling cancels the old appointment and books the new slot")
    void rescheduleReplacesTheAppointment() {
        AvailabilitySlot newSlot = TestFixtures.slot(6L, doctor);
        when(appointmentRepository.findByIdForParty(501L, PATIENT_ID))
                .thenReturn(Optional.of(appointment));
        when(slotRepository.findByIdForUpdate(6L)).thenReturn(Optional.of(newSlot));
        when(appointmentRepository.existsBySlotIdAndStatusIn(eq(6L), anyList())).thenReturn(false);
        when(userRepository.findById(PATIENT_ID)).thenReturn(Optional.of(patient));
        when(reminderRepository.findByAppointmentIdAndSource(501L, ReminderSource.APPOINTMENT))
                .thenReturn(List.of(TestFixtures.reminder(61L, patient)));

        appointmentService.reschedule(PATIENT_ID, 501L,
                new RescheduleAppointmentRequest(6L, ConsultationType.VIRTUAL));

        assertEquals(AppointmentStatus.CANCELLED, appointment.getStatus());
        assertEquals("RESCHEDULED", appointment.getCancellationReason());

        ArgumentCaptor<Appointment> saved = ArgumentCaptor.forClass(Appointment.class);
        verify(appointmentRepository, org.mockito.Mockito.times(2)).save(saved.capture());
        Appointment replacement = saved.getAllValues().get(1);
        assertNotNull(replacement.getRescheduledFrom());
        assertEquals(501L, replacement.getRescheduledFrom().getId().longValue());
        assertEquals(newSlot.getStartAt(), replacement.getStartAt());
        assertEquals(AppointmentStatus.CONFIRMED, replacement.getStatus());
    }

    @Test
    @DisplayName("a reschedule onto an overlapping own appointment is rejected")
    void rescheduleBlocksOverlappingOwnAppointment() {
        AvailabilitySlot newSlot = TestFixtures.slot(6L, doctor);
        when(appointmentRepository.findByIdForParty(501L, PATIENT_ID))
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
                new BookAppointmentRequest(20L, SLOT_ID, ConsultationType.VIRTUAL, null, null, null,
                        null)));
    }

    @Test
    @DisplayName("a reschedule to another doctor's slot is rejected")
    void rescheduleKeepsTheDoctor() {
        User otherDoctorUser = TestFixtures.user(30L, RoleName.DOCTOR);
        Doctor otherDoctor = TestFixtures.doctor(30L, otherDoctorUser,
                TestFixtures.specialty(5, "Dermatology"));
        AvailabilitySlot foreignSlot = TestFixtures.slot(7L, otherDoctor);
        when(appointmentRepository.findByIdForParty(501L, PATIENT_ID))
                .thenReturn(Optional.of(appointment));
        when(slotRepository.findByIdForUpdate(7L)).thenReturn(Optional.of(foreignSlot));

        assertThrows(BusinessRuleViolationException.class, () -> appointmentService.reschedule(
                PATIENT_ID, 501L, new RescheduleAppointmentRequest(7L, null)));
    }
}
