package ir.ArkByte.hamyar.reminder.api.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;

/**
 * Body of PATCH /reminders/{id}/snooze (API 2.2.7). A null {@code minutes} means the default
 * of 10 minutes, resolved by the service.
 */
@Schema(description = "Body of `PATCH /reminders/{id}/snooze`. Optional: an absent body or a null "
        + "`minutes` means 10 minutes.")
public record SnoozeReminderRequest(
        @Schema(description = "Minutes to postpone the reminder by (1 to 1440).", example = "10",
                minimum = "1", maximum = "1440",
                requiredMode = Schema.RequiredMode.NOT_REQUIRED)
        @Min(1) @Max(1440) Integer minutes) {
}
