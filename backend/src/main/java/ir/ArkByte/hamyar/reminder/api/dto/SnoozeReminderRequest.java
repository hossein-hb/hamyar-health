package ir.ArkByte.hamyar.reminder.api.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;

/**
 * Body of PATCH /reminders/{id}/snooze (API 2.2.7). A null {@code minutes} means the default
 * of 10 minutes, resolved by the service.
 */
public record SnoozeReminderRequest(
        @Min(1) @Max(1440) Integer minutes) {
}
