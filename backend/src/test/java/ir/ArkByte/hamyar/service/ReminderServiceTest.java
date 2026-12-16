package ir.ArkByte.hamyar.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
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
import ir.ArkByte.hamyar.common.exception.BusinessRuleViolationException;
import ir.ArkByte.hamyar.common.exception.ConflictException;
import ir.ArkByte.hamyar.common.exception.ResourceNotFoundException;
import ir.ArkByte.hamyar.doctor.domain.AvailabilitySlot;
import ir.ArkByte.hamyar.doctor.domain.Doctor;
import ir.ArkByte.hamyar.doctor.mapper.DoctorMapper;
import ir.ArkByte.hamyar.reminder.api.dto.ReminderResponse;
import ir.ArkByte.hamyar.reminder.api.dto.UpdateReminderLeadTimeRequest;
import ir.ArkByte.hamyar.reminder.domain.Reminder;
import ir.ArkByte.hamyar.reminder.domain.ReminderStatus;
import ir.ArkByte.hamyar.reminder.domain.ReminderType;
import ir.ArkByte.hamyar.reminder.mapper.ReminderMapper;
import ir.ArkByte.hamyar.reminder.repository.ReminderRepository;
import ir.ArkByte.hamyar.reminder.service.ReminderService;
import ir.ArkByte.hamyar.support.TestFixtures;
import ir.ArkByte.hamyar.user.domain.RoleName;
import ir.ArkByte.hamyar.user.domain.User;
import ir.ArkByte.hamyar.user.domain.UserPreference;
import ir.ArkByte.hamyar.user.repository.UserPreferenceRepository;

/**
 * Reminder lifecycle of {@link ReminderService}: automatic creation from a booking, re-timing,
 * cancellation, the per-reminder lead time and the dismiss opt-out.
 */
@ExtendWith(MockitoExtension.class)
class ReminderServiceTest {

    private static final Instant NOW = TestFixtures.NOW;
    private static final ZoneId ZONE = ZoneOffset.UTC;
    private static final long PATIENT_ID = 1L;
    private static final long APPOINTMENT_ID = 501L;

    @Mock private ReminderRepository reminderRepository;
    @Mock private UserPreferenceRepository userPreferenceRepository;
    @Mock private AppointmentRepository appointmentRepository;

    private ReminderService reminderService;
    private User user;

    @BeforeEach
    void setUp() {
        reminderService = new ReminderService(reminderRepository,
                userPreferenceRepository, appointmentRepository,
                new ReminderMapper(), new AppointmentMapper(new DoctorMapper()),
                Clock.fixed(NOW, ZONE), ZONE);
        lenient().when(reminderRepository.save(any(Reminder.class)))
                .thenAnswer(call -> call.getArgument(0));
        user = TestFixtures.user(PATIENT_ID, RoleName.PATIENT);
    }

    // ------------------------------------------------------------------ automatic creation

    @Test
    @DisplayName("booking an appointment creates its confirmed reminder at start minus the lead time")
    void bookingCreatesTheReminder() {
        Appointment appointment = appointment(NOW.plusSeconds(3 * 86400));
        stubDefaultLeadTime(60);
        when(reminderRepository.findByAppointmentId(APPOINTMENT_ID)).thenReturn(List.of());

        Reminder reminder = reminderService.syncAppointmentReminder(appointment);

        assertNotNull(reminder);
        assertEquals(appointment.getStartAt().minus(Duration.ofMinutes(60)), reminder.getRemindAt());
        assertEquals(ReminderType.APPOINTMENT, reminder.getReminderType());
        assertEquals(ReminderStatus.CONFIRMED, reminder.getStatus());
        assertSame(appointment, reminder.getAppointment());
        assertNull(reminder.getLeadTimeMinutes());
        assertNull(reminder.getNotificationSentAt());
        assertTrue(reminder.isActive());
        assertEquals(1, reminder.getRemindBeforeHours());
        assertEquals(0, reminder.getRemindBeforeMinutes());
        verify(reminderRepository).save(reminder);
    }

    @Test
    @DisplayName("a visit booked inside the lead time creates no reminder at all")
    void reminderInsideTheLeadTimeIsNotCreated() {
        Appointment appointment = appointment(NOW.plusSeconds(600));
        stubDefaultLeadTime(60);
        when(reminderRepository.findByAppointmentId(APPOINTMENT_ID)).thenReturn(List.of());

        assertNull(reminderService.syncAppointmentReminder(appointment));
        verify(reminderRepository, never()).save(any(Reminder.class));
    }

    @Test
    @DisplayName("moving the appointment re-times the reminder and re-arms its notification")
    void movingTheAppointmentReTimesTheReminder() {
        Appointment appointment = appointment(NOW.plusSeconds(3 * 86400));
        Reminder existing = reminderOf(appointment);
        existing.markNotificationSent(NOW.minusSeconds(60));
        when(reminderRepository.findByAppointmentId(APPOINTMENT_ID)).thenReturn(List.of(existing));
        stubDefaultLeadTime(60);

        appointment.setStartAt(appointment.getStartAt().plus(Duration.ofHours(2)));
        reminderService.syncAppointmentReminder(appointment);

        assertEquals(appointment.getStartAt().minus(Duration.ofMinutes(60)), existing.getRemindAt());
        assertEquals(ReminderStatus.CONFIRMED, existing.getStatus());
        assertNull(existing.getNotificationSentAt());
    }

    @Test
    @DisplayName("a reminder the user dismissed is never re-armed by an appointment change")
    void dismissedReminderIsNotRearmed() {
        Appointment appointment = appointment(NOW.plusSeconds(3 * 86400));
        Reminder existing = reminderOf(appointment);
        existing.setStatus(ReminderStatus.DISMISSED);
        Instant dismissedAt = existing.getRemindAt();
        when(reminderRepository.findByAppointmentId(APPOINTMENT_ID)).thenReturn(List.of(existing));

        appointment.setStartAt(appointment.getStartAt().plus(Duration.ofHours(5)));
        Reminder synced = reminderService.syncAppointmentReminder(appointment);

        assertSame(existing, synced);
        assertEquals(ReminderStatus.DISMISSED, existing.getStatus());
        assertEquals(dismissedAt, existing.getRemindAt());
        verify(reminderRepository, never()).save(any(Reminder.class));
    }

    @Test
    @DisplayName("a completed reminder stays completed when the appointment moves")
    void completedReminderStaysCompleted() {
        Appointment appointment = appointment(NOW.plusSeconds(3 * 86400));
        Reminder existing = reminderOf(appointment);
        existing.setStatus(ReminderStatus.COMPLETED);
        when(reminderRepository.findByAppointmentId(APPOINTMENT_ID)).thenReturn(List.of(existing));

        reminderService.syncAppointmentReminder(appointment);

        assertEquals(ReminderStatus.COMPLETED, existing.getStatus());
        verify(reminderRepository, never()).save(any(Reminder.class));
    }

    @Test
    @DisplayName("a reminder the system cancelled comes back with the next booking change")
    void cancelledReminderIsRearmed() {
        Appointment appointment = appointment(NOW.plusSeconds(3 * 86400));
        Reminder existing = reminderOf(appointment);
        existing.setStatus(ReminderStatus.CANCELLED);
        when(reminderRepository.findByAppointmentId(APPOINTMENT_ID)).thenReturn(List.of(existing));
        stubDefaultLeadTime(60);

        reminderService.syncAppointmentReminder(appointment);

        assertEquals(ReminderStatus.CONFIRMED, existing.getStatus());
        assertEquals(appointment.getStartAt().minus(Duration.ofMinutes(60)), existing.getRemindAt());
    }

    // ------------------------------------------------------------------ cancellation

    @Test
    @DisplayName("cancelling the appointment cancels only its live reminders")
    void cancelAppointmentRemindersCancelsLiveRows() {
        Appointment appointment = appointment(NOW.plusSeconds(3 * 86400));
        Reminder live = reminderOf(appointment);
        Reminder dismissed = TestFixtures.reminder(62L, user);
        dismissed.setStatus(ReminderStatus.DISMISSED);
        when(reminderRepository.findByAppointmentId(APPOINTMENT_ID))
                .thenReturn(List.of(live, dismissed));

        reminderService.cancelAppointmentReminders(appointment);

        assertEquals(ReminderStatus.CANCELLED, live.getStatus());
        assertEquals(ReminderStatus.DISMISSED, dismissed.getStatus());
    }

    @Test
    @DisplayName("a stale reminder is expired instead of staying queued for delivery")
    void expireReminderCancelsAnUnsentReminder() {
        Reminder reminder = TestFixtures.reminder(4L, user);
        when(reminderRepository.findById(4L)).thenReturn(Optional.of(reminder));

        reminderService.expireReminder(4L);

        assertEquals(ReminderStatus.CANCELLED, reminder.getStatus());
    }

    @Test
    @DisplayName("marking a dispatch records the moment on the reminder")
    void markNotificationSentStoresTheInstant() {
        Reminder reminder = TestFixtures.reminder(4L, user);
        when(reminderRepository.findById(4L)).thenReturn(Optional.of(reminder));

        reminderService.markNotificationSent(4L);

        assertEquals(NOW, reminder.getNotificationSentAt());
    }

    // ------------------------------------------------------------------ user actions

    @Test
    @DisplayName("dismiss switches the notification off with a DISMISSED state")
    void dismissMarksTheReminderDismissed() {
        Appointment appointment = appointment(NOW.plusSeconds(3 * 86400));
        Reminder reminder = reminderOf(appointment);
        when(reminderRepository.findByIdAndUserId(4L, PATIENT_ID)).thenReturn(Optional.of(reminder));
        stubDefaultLeadTime(60);

        ReminderResponse response = reminderService.dismiss(PATIENT_ID, 4L);

        assertEquals(ReminderStatus.DISMISSED, response.status());
        assertEquals(ReminderStatus.DISMISSED, reminder.getStatus());
        assertFalse(reminder.isActive());
        verify(reminderRepository).save(reminder);
    }

    @Test
    @DisplayName("only a confirmed reminder can be dismissed")
    void dismissedReminderCannotBeDismissedAgain() {
        Reminder reminder = TestFixtures.reminder(4L, user);
        reminder.setStatus(ReminderStatus.DISMISSED);
        when(reminderRepository.findByIdAndUserId(4L, PATIENT_ID)).thenReturn(Optional.of(reminder));

        assertThrows(ConflictException.class, () -> reminderService.dismiss(PATIENT_ID, 4L));
    }

    @Test
    @DisplayName("a completed reminder can no longer be completed")
    void completedReminderCannotBeCompleted() {
        Reminder reminder = TestFixtures.reminder(4L, user);
        reminder.setStatus(ReminderStatus.COMPLETED);
        when(reminderRepository.findByIdAndUserId(4L, PATIENT_ID)).thenReturn(Optional.of(reminder));

        assertThrows(ConflictException.class, () -> reminderService.complete(PATIENT_ID, 4L));
    }

    @Test
    @DisplayName("completing records the completion instant on the reminder")
    void completeMarksTheReminderDone() {
        Appointment appointment = appointment(NOW.minusSeconds(60));
        Reminder reminder = reminderOf(appointment);
        when(reminderRepository.findByIdAndUserId(4L, PATIENT_ID)).thenReturn(Optional.of(reminder));
        stubDefaultLeadTime(60);

        ReminderResponse response = reminderService.complete(PATIENT_ID, 4L);

        assertEquals(ReminderStatus.COMPLETED, response.status());
        assertEquals(NOW, reminder.getCompletedAt());
        assertFalse(reminder.isActive());
        verify(reminderRepository).save(reminder);
    }

    @Test
    @DisplayName("the own lead time moves the occurrence and re-arms the notification once")
    void setLeadTimeMovesTheOccurrence() {
        Appointment appointment = appointment(NOW.plusSeconds(10 * 3600));
        Reminder reminder = reminderOf(appointment);
        reminder.markNotificationSent(NOW.minusSeconds(60));
        when(reminderRepository.findByIdAndUserId(4L, PATIENT_ID)).thenReturn(Optional.of(reminder));
        stubDefaultLeadTime(60);

        ReminderResponse response = reminderService.setLeadTime(PATIENT_ID, 4L,
                new UpdateReminderLeadTimeRequest(true, 2, 0));

        assertEquals(appointment.getStartAt().minus(Duration.ofMinutes(120)), response.remindAt());
        assertEquals(120, response.leadTimeMinutes());
        assertEquals(true, response.leadTimeCustomized());
        assertEquals(120, reminder.getLeadTimeMinutes());
        assertTrue(reminder.isActive());
        assertNull(reminder.getNotificationSentAt());
    }

    @Test
    @DisplayName("one hour and twenty minutes before the visit is the offset of the occurrence")
    void setLeadTimeStoresHoursAndMinutesIndependently() {
        Appointment appointment = appointment(NOW.plusSeconds(10 * 3600));
        Reminder reminder = reminderOf(appointment);
        when(reminderRepository.findByIdAndUserId(4L, PATIENT_ID)).thenReturn(Optional.of(reminder));
        stubDefaultLeadTime(60);

        ReminderResponse response = reminderService.setLeadTime(PATIENT_ID, 4L,
                new UpdateReminderLeadTimeRequest(true, 1, 20));

        // sendAt = appointmentAt - (1 * 60 + 20) minutes
        assertEquals(appointment.getStartAt().minus(Duration.ofMinutes(80)), response.remindAt());
        assertEquals(80, response.leadTimeMinutes());
        assertEquals(1, response.remindBeforeHours());
        assertEquals(20, response.remindBeforeMinutes());
        assertEquals(1, reminder.getRemindBeforeHours());
        assertEquals(20, reminder.getRemindBeforeMinutes());
        assertEquals(80, reminder.getLeadTimeMinutes());
        assertEquals(ReminderStatus.CONFIRMED, reminder.getStatus());
    }

    @Test
    @DisplayName("switching the reminder off keeps its offset but stops the message")
    void switchingTheReminderOffKeepsTheOffsetAndSilencesIt() {
        Appointment appointment = appointment(NOW.plusSeconds(10 * 3600));
        Reminder reminder = reminderOf(appointment);
        when(reminderRepository.findByIdAndUserId(4L, PATIENT_ID)).thenReturn(Optional.of(reminder));
        stubDefaultLeadTime(60);

        ReminderResponse response = reminderService.setLeadTime(PATIENT_ID, 4L,
                new UpdateReminderLeadTimeRequest(false, 1, 20));

        assertEquals(false, response.active());
        assertEquals(ReminderStatus.DISMISSED, reminder.getStatus());
        assertEquals(false, reminder.isActive());
        assertEquals(appointment.getStartAt().minus(Duration.ofMinutes(80)), reminder.getRemindAt());
        assertEquals(1, reminder.getRemindBeforeHours());
        assertEquals(20, reminder.getRemindBeforeMinutes());
        when(reminderRepository.findById(4L)).thenReturn(Optional.of(reminder));
        assertFalse(reminderService.isNotificationDue(4L));
    }

    @Test
    @DisplayName("switching an inactive reminder back on re-arms its notification")
    void switchingTheReminderOnReactivatesIt() {
        Appointment appointment = appointment(NOW.plusSeconds(10 * 3600));
        Reminder reminder = reminderOf(appointment);
        reminder.setStatus(ReminderStatus.DISMISSED);
        reminder.setActive(false);
        when(reminderRepository.findByIdAndUserId(4L, PATIENT_ID)).thenReturn(Optional.of(reminder));
        stubDefaultLeadTime(60);

        ReminderResponse response = reminderService.setLeadTime(PATIENT_ID, 4L,
                new UpdateReminderLeadTimeRequest(true, 1, 20));

        assertTrue(response.active());
        assertTrue(reminder.isActive());
        assertEquals(ReminderStatus.CONFIRMED, reminder.getStatus());
        assertEquals(NOW, reminder.getConfirmedAt());
    }

    @Test
    @DisplayName("a delivery is skipped once the reminder was switched off")
    void switchedOffReminderIsNotDue() {
        Reminder reminder = reminderOf(appointment(NOW.plusSeconds(10 * 3600)));
        reminder.setActive(false);
        when(reminderRepository.findById(4L)).thenReturn(Optional.of(reminder));

        assertFalse(reminderService.isNotificationDue(4L));

        reminder.setActive(true);
        assertTrue(reminderService.isNotificationDue(4L));

        reminder.markNotificationSent(NOW.minusSeconds(60));
        assertFalse(reminderService.isNotificationDue(4L));
    }

    @Test
    @DisplayName("a new lead time whose occurrence is already past is rejected with a business rule")
    void setLeadTimeRejectsAPastOccurrence() {
        Appointment appointment = appointment(NOW.plusSeconds(1800));
        Reminder reminder = reminderOf(appointment);
        when(reminderRepository.findByIdAndUserId(4L, PATIENT_ID)).thenReturn(Optional.of(reminder));

        assertThrows(BusinessRuleViolationException.class, () -> reminderService.setLeadTime(
                PATIENT_ID, 4L, new UpdateReminderLeadTimeRequest(true, 2, 0)));
        verify(reminderRepository, never()).save(any(Reminder.class));
    }

    @Test
    @DisplayName("a lead time outside the preference range is rejected")
    void setLeadTimeRejectsAnOutOfRangeValue() {
        Reminder reminder = reminderOf(appointment(NOW.plusSeconds(10 * 3600)));
        when(reminderRepository.findByIdAndUserId(4L, PATIENT_ID)).thenReturn(Optional.of(reminder));

        // 0 h 4 m and 24 h 59 m both fall outside the 5…1440 window of the account preference.
        assertThrows(BusinessRuleViolationException.class, () -> reminderService.setLeadTime(
                PATIENT_ID, 4L, new UpdateReminderLeadTimeRequest(true, 0,
                        UserPreference.MIN_REMINDER_LEAD_TIME_MINUTES - 1)));
        assertThrows(BusinessRuleViolationException.class, () -> reminderService.setLeadTime(
                PATIENT_ID, 4L, new UpdateReminderLeadTimeRequest(true,
                        UserPreference.MAX_REMINDER_LEAD_TIME_MINUTES / 60, 59)));
    }

    @Test
    @DisplayName("a minute that is not a minute part is rejected")
    void setLeadTimeRejectsSixtyMinutes() {
        Reminder reminder = reminderOf(appointment(NOW.plusSeconds(10 * 3600)));
        when(reminderRepository.findByIdAndUserId(4L, PATIENT_ID)).thenReturn(Optional.of(reminder));

        assertThrows(BusinessRuleViolationException.class, () -> reminderService.setLeadTime(
                PATIENT_ID, 4L, new UpdateReminderLeadTimeRequest(true, 1, 60)));
        verify(reminderRepository, never()).save(any(Reminder.class));
    }

    @Test
    @DisplayName("a new lead time on a cancelled appointment is rejected")
    void setLeadTimeRejectsACancelledAppointment() {
        Appointment appointment = appointment(NOW.plusSeconds(10 * 3600));
        appointment.setStatus(AppointmentStatus.CANCELLED);
        Reminder reminder = reminderOf(appointment);
        when(reminderRepository.findByIdAndUserId(4L, PATIENT_ID)).thenReturn(Optional.of(reminder));

        assertThrows(BusinessRuleViolationException.class, () -> reminderService.setLeadTime(
                PATIENT_ID, 4L, new UpdateReminderLeadTimeRequest(true, 0, 30)));
    }

    @Test
    @DisplayName("a new lead time on an expired appointment is rejected")
    void setLeadTimeRejectsAnExpiredAppointment() {
        Appointment appointment = appointment(NOW.plusSeconds(10 * 3600));
        appointment.setStatus(AppointmentStatus.EXPIRED);
        Reminder reminder = reminderOf(appointment);
        when(reminderRepository.findByIdAndUserId(4L, PATIENT_ID)).thenReturn(Optional.of(reminder));

        BusinessRuleViolationException exception = assertThrows(BusinessRuleViolationException.class,
                () -> reminderService.setLeadTime(PATIENT_ID, 4L,
                        new UpdateReminderLeadTimeRequest(true, 0, 30)));
        assertTrue(exception.getMessage().contains("منقضی"));
        verify(reminderRepository, never()).save(any(Reminder.class));
    }

    @Test
    @DisplayName("a new lead time on a completed or non-live appointment is rejected")
    void setLeadTimeRejectsNonLiveAppointment() {
        Appointment appointment = appointment(NOW.plusSeconds(10 * 3600));
        appointment.setStatus(AppointmentStatus.COMPLETED);
        Reminder reminder = reminderOf(appointment);
        when(reminderRepository.findByIdAndUserId(4L, PATIENT_ID)).thenReturn(Optional.of(reminder));

        assertThrows(BusinessRuleViolationException.class, () -> reminderService.setLeadTime(
                PATIENT_ID, 4L, new UpdateReminderLeadTimeRequest(true, 0, 30)));
        verify(reminderRepository, never()).save(any(Reminder.class));
    }

    @Test
    @DisplayName("a new lead time on a started appointment is rejected")
    void setLeadTimeRejectsAStartedAppointment() {
        Appointment appointment = appointment(NOW.minusSeconds(60));
        Reminder reminder = reminderOf(appointment);
        when(reminderRepository.findByIdAndUserId(4L, PATIENT_ID)).thenReturn(Optional.of(reminder));

        assertThrows(BusinessRuleViolationException.class, () -> reminderService.setLeadTime(
                PATIENT_ID, 4L, new UpdateReminderLeadTimeRequest(true, 0, 30)));
    }

    @Test
    @DisplayName("a dismissed reminder comes back to confirmed when the user picks a new time")
    void setLeadTimeReactivatesADismissedReminder() {
        Appointment appointment = appointment(NOW.plusSeconds(10 * 3600));
        Reminder reminder = reminderOf(appointment);
        reminder.setStatus(ReminderStatus.DISMISSED);
        when(reminderRepository.findByIdAndUserId(4L, PATIENT_ID)).thenReturn(Optional.of(reminder));
        stubDefaultLeadTime(60);

        ReminderResponse response = reminderService.setLeadTime(PATIENT_ID, 4L,
                new UpdateReminderLeadTimeRequest(true, 0, 30));

        assertEquals(ReminderStatus.CONFIRMED, response.status());
        assertEquals(NOW, reminder.getConfirmedAt());
        assertEquals(appointment.getStartAt().minus(Duration.ofMinutes(30)), response.remindAt());
    }

    @Test
    @DisplayName("a cancelled reminder cannot be re-timed by the user")
    void setLeadTimeRejectsACancelledReminder() {
        Reminder reminder = reminderOf(appointment(NOW.plusSeconds(10 * 3600)));
        reminder.setStatus(ReminderStatus.CANCELLED);
        when(reminderRepository.findByIdAndUserId(4L, PATIENT_ID)).thenReturn(Optional.of(reminder));

        assertThrows(ConflictException.class, () -> reminderService.setLeadTime(PATIENT_ID, 4L,
                new UpdateReminderLeadTimeRequest(true, 0, 30)));
    }

    @Test
    @DisplayName("another user's reminder is reported as not found")
    void foreignReminderIsNotFound() {
        when(reminderRepository.findByIdAndUserId(4L, 2L)).thenReturn(Optional.empty());

        assertThrows(ResourceNotFoundException.class,
                () -> reminderService.get(2L, 4L));
    }

    // ------------------------------------------------------------------ lead-time preference

    @Test
    @DisplayName("the lead time falls back to one hour without a preferences row")
    void leadTimeDefaultsToOneHour() {
        when(userPreferenceRepository.findByUserId(PATIENT_ID)).thenReturn(Optional.empty());

        assertEquals(UserPreference.DEFAULT_REMINDER_LEAD_TIME_MINUTES,
                reminderService.leadTimeMinutes(PATIENT_ID));
        assertEquals(60, reminderService.leadTimeMinutes(PATIENT_ID));
    }

    @Test
    @DisplayName("the lead time comes from the user's own preferences")
    void leadTimeUsesThePreference() {
        UserPreference preference = TestFixtures.preferences(user);
        preference.setReminderLeadTimeMinutes(30);
        when(userPreferenceRepository.findByUserId(PATIENT_ID))
                .thenReturn(Optional.of(preference));

        assertEquals(30, reminderService.leadTimeMinutes(PATIENT_ID));
    }

    @Test
    @DisplayName("changing the preference re-times the reminders that follow it")
    void realignUsesTheNewLeadTime() {
        Appointment appointment = appointment(NOW.plusSeconds(3 * 86400));
        stubDefaultLeadTime(120);
        when(appointmentRepository.findUpcomingForPatient(eq(PATIENT_ID), anyList(), any(Instant.class)))
                .thenReturn(List.of(appointment));
        when(reminderRepository.findByAppointmentId(APPOINTMENT_ID)).thenReturn(List.of());

        reminderService.realignAppointmentReminders(PATIENT_ID);

        ArgumentCaptor<Reminder> saved = ArgumentCaptor.forClass(Reminder.class);
        verify(reminderRepository).save(saved.capture());
        assertEquals(appointment.getStartAt().minus(Duration.ofMinutes(120)),
                saved.getValue().getRemindAt());
    }

    @Test
    @DisplayName("changing the preference leaves a reminder with its own lead time alone")
    void realignSkipsCustomLeadTimes() {
        Appointment appointment = appointment(NOW.plusSeconds(3 * 86400));
        Reminder reminder = reminderOf(appointment);
        reminder.setLeadTimeMinutes(120);
        Instant customTime = reminder.getRemindAt();
        when(appointmentRepository.findUpcomingForPatient(eq(PATIENT_ID), anyList(), any(Instant.class)))
                .thenReturn(List.of(appointment));
        when(reminderRepository.findByAppointmentId(APPOINTMENT_ID)).thenReturn(List.of(reminder));

        reminderService.realignAppointmentReminders(PATIENT_ID);

        assertEquals(customTime, reminder.getRemindAt());
        assertEquals(120, reminder.getLeadTimeMinutes());
        verify(reminderRepository, never()).save(any(Reminder.class));
    }

    @Test
    @DisplayName("changing the preference leaves a dismissed reminder alone")
    void realignSkipsDismissedReminders() {
        Appointment appointment = appointment(NOW.plusSeconds(3 * 86400));
        Reminder reminder = reminderOf(appointment);
        reminder.setStatus(ReminderStatus.DISMISSED);
        Instant dismissedTime = reminder.getRemindAt();
        when(appointmentRepository.findUpcomingForPatient(eq(PATIENT_ID), anyList(), any(Instant.class)))
                .thenReturn(List.of(appointment));
        when(reminderRepository.findByAppointmentId(APPOINTMENT_ID)).thenReturn(List.of(reminder));

        reminderService.realignAppointmentReminders(PATIENT_ID);

        assertEquals(ReminderStatus.DISMISSED, reminder.getStatus());
        assertEquals(dismissedTime, reminder.getRemindAt());
        verify(reminderRepository, never()).save(any(Reminder.class));
    }

    private void stubDefaultLeadTime(int minutes) {
        UserPreference preference = TestFixtures.preferences(user);
        preference.setReminderLeadTimeMinutes(minutes);
        lenient().when(userPreferenceRepository.findByUserId(PATIENT_ID))
                .thenReturn(Optional.of(preference));
    }

    /** A confirmed reminder already attached to the given appointment, one hour before its start. */
    private Reminder reminderOf(Appointment appointment) {
        Reminder reminder = TestFixtures.reminder(4L, user);
        reminder.setAppointment(appointment);
        reminder.setRemindAt(appointment.getStartAt().minus(Duration.ofMinutes(60)));
        return reminder;
    }

    private Appointment appointment(Instant startAt) {
        User doctorUser = TestFixtures.user(20L, RoleName.DOCTOR);
        Doctor doctor = TestFixtures.doctor(20L, doctorUser, TestFixtures.specialty(3, "Cardiology"));
        AvailabilitySlot slot = TestFixtures.slot(5L, doctor);
        slot.setStartAt(startAt);
        slot.setEndAt(startAt.plusSeconds(1800));
        Appointment appointment = TestFixtures.appointment(APPOINTMENT_ID, user, doctor, slot, null);
        appointment.setStatus(AppointmentStatus.CONFIRMED);
        return appointment;
    }
}
