package ir.ArkByte.hamyar.reminder.api.dto;

import java.time.Instant;

import ir.ArkByte.hamyar.reminder.domain.RepeatRule;
import ir.ArkByte.hamyar.reminder.domain.ReminderSource;
import ir.ArkByte.hamyar.reminder.domain.ReminderStatus;
import ir.ArkByte.hamyar.reminder.domain.ReminderType;

/** Parsed but unconfirmed reminder draft (API 3.2.1, 3.2.3). */
public record DraftReminderResponse(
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
        Instant updatedAt,
        String originalText,
        boolean needsConfirmation) {
}
