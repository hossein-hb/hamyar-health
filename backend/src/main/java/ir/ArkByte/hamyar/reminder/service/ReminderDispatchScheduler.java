package ir.ArkByte.hamyar.reminder.service;

import java.time.Clock;
import java.time.Instant;
import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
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
 * it asks the notification service to deliver the reminder, then records on the row that the
 * dispatch happened, so the next poll cannot send the same occurrence twice.</p>
 *
 * <p>No transaction spans the batch: every reminder is delivered and marked in its own
 * transaction, so one broken mailbox cannot roll back the reminders that already went out. A
 * failure is logged and the row stays unsent, which means the next poll retries it.</p>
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

    public ReminderDispatchScheduler(ReminderRepository reminderRepository,
                                     ReminderService reminderService,
                                     NotificationService notificationService, Clock clock) {
        this.reminderRepository = reminderRepository;
        this.reminderService = reminderService;
        this.notificationService = notificationService;
        this.clock = clock;
    }

    /** Polls the due reminders; the interval is configurable without touching the code. */
    @Scheduled(fixedDelayString = "${hamyar.reminder.dispatch-interval-ms:60000}",
            initialDelayString = "${hamyar.reminder.dispatch-initial-delay-ms:60000}")
    public void dispatchDueReminders() {
        Instant now = clock.instant();
        List<Reminder> due = reminderRepository.findDueForNotification(now,
                PageRequest.of(0, BATCH_SIZE));
        for (Reminder reminder : due) {
            try {
                notificationService.notifyReminder(reminder.getUser(), reminder.getId(),
                        reminder.getTitle(), reminder.getRemindAt());
                reminderService.markNotificationSent(reminder.getId());
            } catch (RuntimeException exception) {
                log.warn("reminder {} could not be dispatched: {}", reminder.getId(),
                        exception.getClass().getSimpleName());
            }
        }
    }
}
