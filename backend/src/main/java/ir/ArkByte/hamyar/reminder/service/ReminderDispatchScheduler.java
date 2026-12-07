package ir.ArkByte.hamyar.reminder.service;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.PageRequest;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import ir.ArkByte.hamyar.notification.service.NotificationService;
import ir.ArkByte.hamyar.reminder.domain.Reminder;
import ir.ArkByte.hamyar.reminder.repository.ReminderRepository;

/**
 * Takes due reminders and hands them to {@link NotificationService}.
 *
 * <p>The reminder loop is deliberately dumb: it owns no message text and no channel. For each row
 * it re-reads the row (a settings change since the poll must be honoured), asks the notification
 * service to deliver the reminder, then records on the row that the dispatch happened, so the next
 * poll cannot send the same occurrence twice.</p>
 *
 * <p>Only reminders inside the allowed delay window are delivered. A reminder whose time fell out
 * of that window (a restart or an outage), whose appointment already started, or whose appointment
 * was cancelled is expired instead: it is cancelled on the row, so a stale message never goes out
 * after the server comes back.</p>
 *
 * <p>No transaction spans the batch: every reminder is delivered and marked in its own
 * transaction, so one broken mailbox cannot roll back the reminders that already went out. A
 * failure is logged and the row stays unsent, which means the next poll retries it inside the
 * window.</p>
 */
@Component
public class ReminderDispatchScheduler {

    private static final Logger log = LoggerFactory.getLogger(ReminderDispatchScheduler.class);
    /** Upper bound of rows handled per poll; the next poll picks up whatever is left. */
    private static final int BATCH_SIZE = 100;

    private final ReminderRepository reminderRepository;
    private final ReminderService reminderService;
    private final NotificationService notificationService;
    private final Clock clock;
    /** How late a reminder may still be delivered; anything older is expired instead. */
    private final long maxDelayMinutes;

    public ReminderDispatchScheduler(ReminderRepository reminderRepository,
                                     ReminderService reminderService,
                                     NotificationService notificationService, Clock clock,
                                     @Value("${hamyar.reminder.dispatch-max-delay-minutes:30}")
                                     long maxDelayMinutes) {
        this.reminderRepository = reminderRepository;
        this.reminderService = reminderService;
        this.notificationService = notificationService;
        this.clock = clock;
        this.maxDelayMinutes = maxDelayMinutes;
    }

    /** Polls the due reminders; the interval and the delay window are configurable. */
    @Scheduled(fixedDelayString = "${hamyar.reminder.dispatch-interval-ms:60000}",
            initialDelayString = "${hamyar.reminder.dispatch-initial-delay-ms:60000}")
    public void dispatchDueReminders() {
        Instant now = clock.instant();
        Instant earliest = now.minus(Duration.ofMinutes(maxDelayMinutes));

        expireStaleReminders(now, earliest);

        List<Reminder> due = reminderRepository.findDueForNotification(now, earliest,
                PageRequest.of(0, BATCH_SIZE));
        for (Reminder reminder : due) {
            try {
                // The switch, the state and the sent marker may have changed since the poll.
                if (!reminderService.isNotificationDue(reminder.getId())) {
                    continue;
                }
                notificationService.notifyReminder(reminder.getUser(), reminder.getId(),
                        reminder.getTitle(), reminder.getRemindAt());
                reminderService.markNotificationSent(reminder.getId());
            } catch (RuntimeException exception) {
                log.warn("reminder {} could not be dispatched: {}", reminder.getId(),
                        exception.getClass().getSimpleName());
            }
        }
    }

    /** Cancels what can no longer be delivered: expired window, started or cancelled appointment. */
    private void expireStaleReminders(Instant now, Instant earliest) {
        List<Reminder> stale = reminderRepository.findStaleForNotification(now, earliest,
                PageRequest.of(0, BATCH_SIZE));
        for (Reminder reminder : stale) {
            try {
                reminderService.expireReminder(reminder.getId());
            } catch (RuntimeException exception) {
                log.warn("reminder {} could not be expired: {}", reminder.getId(),
                        exception.getClass().getSimpleName());
            }
        }
    }
}
