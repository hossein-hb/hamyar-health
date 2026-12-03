package ir.ArkByte.hamyar.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Duration;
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

import ir.ArkByte.hamyar.appointment.domain.Appointment;
import ir.ArkByte.hamyar.appointment.domain.AppointmentStatus;
import ir.ArkByte.hamyar.appointment.mapper.AppointmentMapper;
import ir.ArkByte.hamyar.appointment.repository.AppointmentRepository;
import ir.ArkByte.hamyar.common.exception.ConflictException;
import ir.ArkByte.hamyar.common.exception.ResourceNotFoundException;
import ir.ArkByte.hamyar.doctor.domain.AvailabilitySlot;
import ir.ArkByte.hamyar.doctor.domain.Doctor;
import ir.ArkByte.hamyar.doctor.mapper.DoctorMapper;
import ir.ArkByte.hamyar.reminder.api.dto.ReminderResponse;
import ir.ArkByte.hamyar.reminder.api.dto.SnoozeReminderRequest;
import ir.ArkByte.hamyar.reminder.api.dto.UpdateReminderRequest;
import ir.ArkByte.hamyar.reminder.domain.Reminder;
import ir.ArkByte.hamyar.reminder.domain.ReminderSource;
import ir.ArkByte.hamyar.reminder.domain.ReminderStatus;
import ir.ArkByte.hamyar.reminder.domain.ReminderType;
import ir.ArkByte.hamyar.reminder.mapper.ReminderMapper;
import ir.ArkByte.hamyar.reminder.repository.ReminderActionRepository;
import ir.ArkByte.hamyar.reminder.repository.ReminderRepository;
import ir.ArkByte.hamyar.reminder.service.ReminderService;
import ir.ArkByte.hamyar.support.TestFixtures;
import ir.ArkByte.hamyar.user.domain.RoleName;
import ir.ArkByte.hamyar.user.domain.User;
import ir.ArkByte.hamyar.user.domain.UserPreference;
import ir.ArkByte.hamyar.user.repository.UserPreferenceRepository;
import ir.ArkByte.hamyar.user.repository.UserRepository;

/** Snooze, lead-time scheduling and dispatch marking of {@link ReminderService}. */
@ExtendWith(MockitoExtension.class)
class ReminderServiceTest {

    private static final Instant NOW = TestFixtures.NOW;
    private static final ZoneId ZONE = ZoneOffset.UTC;

    @Mock private ReminderRepository reminderRepository;
    @Mock private ReminderActionRepository reminderActionRepository;
    @Mock private UserRepository userRepository;
    @Mock private UserPreferenceRepository userPreferenceRepository;
    @Mock private AppointmentRepository appointmentRepository;

    private ReminderService reminderService;
    private User user;

    @BeforeEach
    void setUp() {
        reminderService = new ReminderService(reminderRepository, reminderActionRepository,
                userRepository, userPreferenceRepository, appointmentRepository,
                new ReminderMapper(), new AppointmentMapper(new DoctorMapper()),
                Clock.fixed(NOW, ZONE), ZONE);
        lenient().when(reminderRepository.save(any(Reminder.class)))
                .thenAnswer(call -> call.getArgument(0));
        user = TestFixtures.user(1L, RoleName.PATIENT);
    }

    @Test
    @DisplayName("snooze shifts a future reminder by the requested minutes")
    void snoozeShiftsFutureReminder() {
        Reminder reminder = TestFixtures.reminder(4L, user);
        when(reminderRepository.findByIdAndUserId(4L, 1L)).thenReturn(Optional.of(reminder));

        ReminderResponse response = reminderService.snooze(1L, 4L, new SnoozeReminderRequest(15));

        assertEquals(NOW.plusSeconds(3600 + 15 * 60), response.remindAt());
        assertEquals(ReminderStatus.CONFIRMED, response.status());
    }

    @Test
    @DisplayName("snoozing an overdue reminder counts from now, not from the missed time")
    void snoozeOfOverdueReminderStartsFromNow() {
        Reminder reminder = TestFixtures.reminder(4L, user);
        reminder.setRemindAt(NOW.minusSeconds(3600));
        when(reminderRepository.findByIdAndUserId(4L, 1L)).thenReturn(Optional.of(reminder));

        ReminderResponse response = reminderService.snooze(1L, 4L, new SnoozeReminderRequest(10));

        assertEquals(NOW.plusSeconds(600), response.remindAt());
    }

    @Test
    @DisplayName("snoozing re-arms the notification of the moved occurrence")
    void snoozeClearsTheSentMarker() {
        Reminder reminder = TestFixtures.reminder(4L, user);
        reminder.markNotificationSent(NOW.minusSeconds(60));
        when(reminderRepository.findByIdAndUserId(4L, 1L)).thenReturn(Optional.of(reminder));

        reminderService.snooze(1L, 4L, new SnoozeReminderRequest(10));

        assertNull(reminder.getNotificationSentAt());
    }

    @Test
    @DisplayName("editing the time re-arms the notification")
    void updateClearsTheSentMarker() {
        Reminder reminder = TestFixtures.reminder(4L, user);
        reminder.markNotificationSent(NOW.minusSeconds(60));
        when(reminderRepository.findByIdAndUserId(4L, 1L)).thenReturn(Optional.of(reminder));

        reminderService.update(1L, 4L, new UpdateReminderRequest("عنوان", "شرح",
                NOW.plusSeconds(9000), ReminderType.PREPARATION));

        assertNull(reminder.getNotificationSentAt());
    }

    @Test
    @DisplayName("a completed reminder can no longer be snoozed")
    void completedReminderCannotBeSnoozed() {
        Reminder reminder = TestFixtures.reminder(4L, user);
        reminder.setStatus(ReminderStatus.COMPLETED);
        when(reminderRepository.findByIdAndUserId(4L, 1L)).thenReturn(Optional.of(reminder));

        assertThrows(ConflictException.class,
                () -> reminderService.snooze(1L, 4L, new SnoozeReminderRequest(10)));
    }

    @Test
    @DisplayName("another user's reminder is reported as not found")
    void foreignReminderIsNotFound() {
        when(reminderRepository.findByIdAndUserId(4L, 2L)).thenReturn(Optional.empty());

        assertThrows(ResourceNotFoundException.class,
                () -> reminderService.snooze(2L, 4L, new SnoozeReminderRequest(10)));
    }

    @Test
    @DisplayName("the lead time falls back to one hour without a preferences row")
    void leadTimeDefaultsToOneHour() {
        when(userPreferenceRepository.findByUserId(1L)).thenReturn(Optional.empty());

        assertEquals(UserPreference.DEFAULT_REMINDER_LEAD_TIME_MINUTES,
                reminderService.leadTimeMinutes(1L));
        assertEquals(60, reminderService.leadTimeMinutes(1L));
    }

    @Test
    @DisplayName("the lead time comes from the user's own preferences")
    void leadTimeUsesThePreference() {
        UserPreference preference = TestFixtures.preferences(user);
        preference.setReminderLeadTimeMinutes(30);
        when(userPreferenceRepository.findByUserId(1L)).thenReturn(Optional.of(preference));

        assertEquals(30, reminderService.leadTimeMinutes(1L));
    }

    @Test
    @DisplayName("the appointment reminder fires at start minus the patient's lead time")
    void appointmentReminderUsesTheLeadTime() {
        Appointment appointment = appointment(NOW.plusSeconds(3 * 86400));
        when(userPreferenceRepository.findByUserId(1L)).thenReturn(Optional.empty());
        when(reminderRepository.findByAppointmentIdAndSource(501L, ReminderSource.APPOINTMENT))
                .thenReturn(List.of());

        Reminder reminder = reminderService.syncAppointmentReminder(appointment);

        assertNotNull(reminder);
        assertEquals(appointment.getStartAt().minus(Duration.ofMinutes(60)),
                reminder.getRemindAt());
        assertEquals(ReminderType.APPOINTMENT, reminder.getReminderType());
        assertEquals(ReminderSource.APPOINTMENT, reminder.getSource());
        assertEquals(ReminderStatus.CONFIRMED, reminder.getStatus());
        assertNull(reminder.getNotificationSentAt());
        verify(reminderRepository).save(reminder);
    }

    @Test
    @DisplayName("a lead time without room before the visit cancels the reminder")
    void reminderInsideTheLeadTimeIsCancelled() {
        Appointment appointment = appointment(NOW.plusSeconds(600));
        Reminder existing = TestFixtures.reminder(61L, user);
        existing.setSource(ReminderSource.APPOINTMENT);
        existing.setAppointment(appointment);
        when(userPreferenceRepository.findByUserId(1L)).thenReturn(Optional.empty());
        when(reminderRepository.findByAppointmentIdAndSource(501L, ReminderSource.APPOINTMENT))
                .thenReturn(List.of(existing));

        assertNull(reminderService.syncAppointmentReminder(appointment));
        assertEquals(ReminderStatus.CANCELLED, existing.getStatus());
    }

    @Test
    @DisplayName("changing the lead time re-times every future appointment reminder")
    void realignUsesTheNewLeadTime() {
        Appointment appointment = appointment(NOW.plusSeconds(3 * 86400));
        UserPreference preference = TestFixtures.preferences(user);
        preference.setReminderLeadTimeMinutes(120);
        when(userPreferenceRepository.findByUserId(1L)).thenReturn(Optional.of(preference));
        when(appointmentRepository.findUpcomingForPatient(eq(1L), anyList(), any(Instant.class)))
                .thenReturn(List.of(appointment));
        when(reminderRepository.findByAppointmentIdAndSource(501L, ReminderSource.APPOINTMENT))
                .thenReturn(List.of());

        reminderService.realignAppointmentReminders(1L);

        ArgumentCaptor<Reminder> saved = ArgumentCaptor.forClass(Reminder.class);
        verify(reminderRepository).save(saved.capture());
        assertEquals(appointment.getStartAt().minus(Duration.ofMinutes(120)),
                saved.getValue().getRemindAt());
    }

    @Test
    @DisplayName("marking a dispatch records the moment on the reminder")
    void markNotificationSentStoresTheInstant() {
        Reminder reminder = TestFixtures.reminder(4L, user);
        when(reminderRepository.findById(4L)).thenReturn(Optional.of(reminder));

        reminderService.markNotificationSent(4L);

        assertEquals(NOW, reminder.getNotificationSentAt());
        assertTrue(reminder.getNotificationSentAt().isAfter(NOW.minusSeconds(1)));
    }

    private Appointment appointment(Instant startAt) {
        User doctorUser = TestFixtures.user(20L, RoleName.DOCTOR);
        Doctor doctor = TestFixtures.doctor(20L, doctorUser, TestFixtures.specialty(3, "Cardiology"));
        AvailabilitySlot slot = TestFixtures.slot(5L, doctor);
        slot.setStartAt(startAt);
        slot.setEndAt(startAt.plusSeconds(1800));
        Appointment appointment = TestFixtures.appointment(501L, user, doctor, slot, null);
        appointment.setStatus(AppointmentStatus.CONFIRMED);
        return appointment;
    }
}
