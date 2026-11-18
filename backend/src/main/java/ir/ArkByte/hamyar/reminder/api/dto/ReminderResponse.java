package ir.ArkByte.hamyar.reminder.api.dto;

import java.time.Instant;

import ir.ArkByte.hamyar.reminder.domain.RepeatRule;
import ir.ArkByte.hamyar.reminder.domain.ReminderSource;
import ir.ArkByte.hamyar.reminder.domain.ReminderStatus;
import ir.ArkByte.hamyar.reminder.domain.ReminderType;

/** One reminder of the user, including appointment reminders (API 2.2). */
public record ReminderResponse(
        Long id,
        String title,
        String description,
        Instant remindAt,
        ReminderType type,
        RepeatRule repeatRule,
        ReminderStatus status,
        ReminderSource source,
        boolean notifyFamily,
        Long appointmentId,
        boolean overdue,
        Instant createdAt,
        Instant updatedAt) {
}
