package ir.ArkByte.hamyar.reminder.api.dto;

import java.time.Instant;

import ir.ArkByte.hamyar.reminder.domain.RepeatRule;
import ir.ArkByte.hamyar.reminder.domain.ReminderType;
import jakarta.validation.constraints.Future;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * Body of POST /reminders (API 2.2.1). The API allows a 200 character title but the
 * {@code reminders.title} column is 150, so the database limit wins.
 */
public record CreateReminderRequest(
        @NotBlank @Size(max = 150) String title,
        @Size(max = 2000) String description,
        @NotNull @Future Instant remindAt,
        @NotNull ReminderType type,
        RepeatRule repeatRule,
        boolean notifyFamily) {
}
