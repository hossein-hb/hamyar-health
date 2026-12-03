package ir.ArkByte.hamyar.reminder.service;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import ir.ArkByte.hamyar.notification.service.NotificationService;
import ir.ArkByte.hamyar.reminder.domain.Reminder;
import ir.ArkByte.hamyar.reminder.repository.ReminderRepository;
import ir.ArkByte.hamyar.support.TestFixtures;
import ir.ArkByte.hamyar.user.domain.RoleName;
import ir.ArkByte.hamyar.user.domain.User;

/** Dispatch loop of the reminder scheduler: one delivery per due row, failures isolated. */
@ExtendWith(MockitoExtension.class)
class ReminderDispatchSchedulerTest {

    private static final Instant NOW = TestFixtures.NOW;

    @Mock private ReminderRepository reminderRepository;
    @Mock private ReminderService reminderService;
    @Mock private NotificationService notificationService;

    private ReminderDispatchScheduler scheduler;
    private Reminder first;
    private Reminder second;

    @BeforeEach
    void setUp() {
        scheduler = new ReminderDispatchScheduler(reminderRepository, reminderService,
                notificationService, Clock.fixed(NOW, ZoneOffset.UTC));
        User user = TestFixtures.user(1L, RoleName.PATIENT);
        first = TestFixtures.reminder(1L, user);
        first.setRemindAt(NOW.minusSeconds(60));
        second = TestFixtures.reminder(2L, user);
        second.setRemindAt(NOW.minusSeconds(30));
    }

    @Test
    @DisplayName("every due reminder is delivered and marked as sent")
    void dueRemindersAreDispatched() {
        when(reminderRepository.findDueForNotification(any(Instant.class), any()))
                .thenReturn(List.of(first, second));

        scheduler.dispatchDueReminders();

        verify(notificationService).notifyReminder(any(User.class), eq(1L), anyString(),
                eq(first.getRemindAt()));
        verify(notificationService).notifyReminder(any(User.class), eq(2L), anyString(),
                eq(second.getRemindAt()));
        verify(reminderService).markNotificationSent(1L);
        verify(reminderService).markNotificationSent(2L);
    }

    @Test
    @DisplayName("a failing reminder does not stop the remaining ones and stays unsent")
    void oneFailureDoesNotStopTheBatch() {
        when(reminderRepository.findDueForNotification(any(Instant.class), any()))
                .thenReturn(List.of(first, second));
        doThrow(new IllegalStateException("mail down")).when(notificationService)
                .notifyReminder(any(User.class), eq(1L), anyString(), any(Instant.class));

        scheduler.dispatchDueReminders();

        verify(reminderService, never()).markNotificationSent(1L);
        verify(reminderService).markNotificationSent(2L);
    }

    @Test
    @DisplayName("nothing due means no delivery at all")
    void emptyPollDoesNothing() {
        when(reminderRepository.findDueForNotification(any(Instant.class), any()))
                .thenReturn(List.of());

        scheduler.dispatchDueReminders();

        verify(notificationService, never()).notifyReminder(any(), any(), anyString(), any());
    }
}
