package ir.ArkByte.hamyar.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import ir.ArkByte.hamyar.appointment.mapper.AppointmentMapper;
import ir.ArkByte.hamyar.appointment.repository.AppointmentRepository;
import ir.ArkByte.hamyar.common.exception.ConflictException;
import ir.ArkByte.hamyar.common.exception.ResourceNotFoundException;
import ir.ArkByte.hamyar.doctor.mapper.DoctorMapper;
import ir.ArkByte.hamyar.reminder.api.dto.ReminderResponse;
import ir.ArkByte.hamyar.reminder.api.dto.SnoozeReminderRequest;
import ir.ArkByte.hamyar.reminder.domain.Reminder;
import ir.ArkByte.hamyar.reminder.domain.ReminderStatus;
import ir.ArkByte.hamyar.reminder.mapper.ReminderMapper;
import ir.ArkByte.hamyar.reminder.repository.ReminderActionRepository;
import ir.ArkByte.hamyar.reminder.repository.ReminderRepository;
import ir.ArkByte.hamyar.reminder.service.ReminderService;
import ir.ArkByte.hamyar.support.TestFixtures;
import ir.ArkByte.hamyar.user.domain.RoleName;
import ir.ArkByte.hamyar.user.domain.User;
import ir.ArkByte.hamyar.user.repository.UserRepository;

/** Snooze and ownership rules of {@link ReminderService}. */
@ExtendWith(MockitoExtension.class)
class ReminderServiceTest {

    private static final Instant NOW = TestFixtures.NOW;
    private static final ZoneId ZONE = ZoneOffset.UTC;

    @Mock private ReminderRepository reminderRepository;
    @Mock private ReminderActionRepository reminderActionRepository;
    @Mock private UserRepository userRepository;
    @Mock private AppointmentRepository appointmentRepository;

    private ReminderService reminderService;

    @BeforeEach
    void setUp() {
        reminderService = new ReminderService(reminderRepository, reminderActionRepository,
                userRepository, appointmentRepository, new ReminderMapper(),
                new AppointmentMapper(new DoctorMapper()), Clock.fixed(NOW, ZONE), ZONE);
        lenient().when(reminderRepository.save(any(Reminder.class)))
                .thenAnswer(call -> call.getArgument(0));
    }

    @Test
    @DisplayName("snooze shifts a future reminder by the requested minutes")
    void snoozeShiftsFutureReminder() {
        User user = TestFixtures.user(1L, RoleName.PATIENT);
        Reminder reminder = TestFixtures.reminder(4L, user);
        when(reminderRepository.findByIdAndUserId(4L, 1L)).thenReturn(Optional.of(reminder));

        ReminderResponse response = reminderService.snooze(1L, 4L, new SnoozeReminderRequest(15));

        assertEquals(NOW.plusSeconds(3600 + 15 * 60), response.remindAt());
        assertEquals(ReminderStatus.CONFIRMED, response.status());
    }

    @Test
    @DisplayName("snoozing an overdue reminder counts from now, not from the missed time")
    void snoozeOfOverdueReminderStartsFromNow() {
        User user = TestFixtures.user(1L, RoleName.PATIENT);
        Reminder reminder = TestFixtures.reminder(4L, user);
        reminder.setRemindAt(NOW.minusSeconds(3600));
        when(reminderRepository.findByIdAndUserId(4L, 1L)).thenReturn(Optional.of(reminder));

        ReminderResponse response = reminderService.snooze(1L, 4L, new SnoozeReminderRequest(10));

        assertEquals(NOW.plusSeconds(600), response.remindAt());
    }

    @Test
    @DisplayName("a completed reminder can no longer be snoozed")
    void completedReminderCannotBeSnoozed() {
        User user = TestFixtures.user(1L, RoleName.PATIENT);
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
}
