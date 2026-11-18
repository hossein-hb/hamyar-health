package ir.ArkByte.hamyar.reminder.service;

import java.time.Instant;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.List;

import ir.ArkByte.hamyar.reminder.domain.Reminder;
import ir.ArkByte.hamyar.reminder.domain.RepeatRule;

/**
 * Expands the single-row repeating reminder model of ERD D32 into concrete occurrences.
 *
 * <p>{@code reminders.remind_at} always holds the next occurrence, so nothing before it is
 * materialised and nothing is duplicated in the database. The day boundaries and the repeat step
 * are evaluated in the user-facing zone, which keeps "every day at 08:00" stable across a
 * daylight-saving change.</p>
 */
final class ReminderOccurrences {

    /** Safety cap against a corrupt rule or a century-old row. */
    private static final int MAX_STEPS = 5_000;

    private ReminderOccurrences() {
    }

    /** Occurrences of the reminder inside {@code [dayStart, dayEnd)}, ascending. */
    static List<Instant> within(Reminder reminder, Instant dayStart, Instant dayEnd, ZoneId zone) {
        Instant remindAt = reminder.getRemindAt();
        if (remindAt == null) {
            return List.of();
        }
        RepeatRule rule = reminder.getRepeatRule();
        if (rule == null) {
            boolean inside = !remindAt.isBefore(dayStart) && remindAt.isBefore(dayEnd);
            return inside ? List.of(remindAt) : List.of();
        }

        List<Instant> occurrences = new ArrayList<>();
        ZonedDateTime cursor = remindAt.atZone(zone);
        for (int step = 0; step < MAX_STEPS && cursor.toInstant().isBefore(dayEnd); step++) {
            Instant instant = cursor.toInstant();
            if (!instant.isBefore(dayStart)) {
                occurrences.add(instant);
            }
            cursor = advance(cursor, rule);
        }
        return occurrences;
    }

    /**
     * Next occurrence after the current one, always later than {@code now} so that completing an
     * early reminder does not leave it due again in the same minute.
     */
    static Instant next(Reminder reminder, Instant now, ZoneId zone) {
        Instant remindAt = reminder.getRemindAt();
        RepeatRule rule = reminder.getRepeatRule();
        if (remindAt == null || rule == null) {
            return remindAt;
        }
        ZonedDateTime cursor = advance(remindAt.atZone(zone), rule);
        for (int step = 0; step < MAX_STEPS && !cursor.toInstant().isAfter(now); step++) {
            cursor = advance(cursor, rule);
        }
        return cursor.toInstant();
    }

    private static ZonedDateTime advance(ZonedDateTime cursor, RepeatRule rule) {
        return switch (rule) {
            case DAILY -> cursor.plusDays(1);
            case WEEKLY -> cursor.plusWeeks(1);
            case MONTHLY -> cursor.plusMonths(1);
        };
    }
}
