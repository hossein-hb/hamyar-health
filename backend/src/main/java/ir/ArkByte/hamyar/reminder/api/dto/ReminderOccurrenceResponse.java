package ir.ArkByte.hamyar.reminder.api.dto;

import java.time.Instant;

import ir.ArkByte.hamyar.reminder.domain.ReminderStatus;
import ir.ArkByte.hamyar.reminder.domain.ReminderType;

/** One computed occurrence of a repeating reminder for a given day (API 2.2.3, 2.3.1). */
public record ReminderOccurrenceResponse(
        Long reminderId,
        String title,
        ReminderType type,
        Instant time,
        ReminderStatus status,
        boolean notifyFamily,
        boolean overdue) {
}
