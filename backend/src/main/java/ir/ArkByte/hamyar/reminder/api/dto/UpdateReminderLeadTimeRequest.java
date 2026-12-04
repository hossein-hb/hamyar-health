package ir.ArkByte.hamyar.reminder.api.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import ir.ArkByte.hamyar.user.domain.UserPreference;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

/**
 * Body of {@code PATCH /reminders/{id}/lead-time}: the reminder's own time before its appointment.
 *
 * <p>The range is the one of the account preference ({@code reminderLeadTimeMinutes}), so a
 * per-reminder value can never be broader than the general setting.</p>
 */
@Schema(description = "The reminder's own time before its appointment.")
public record UpdateReminderLeadTimeRequest(
        @Schema(description = "Minutes before the appointment start at which the notification fires.",
                example = "120",
                minimum = "" + UserPreference.MIN_REMINDER_LEAD_TIME_MINUTES,
                maximum = "" + UserPreference.MAX_REMINDER_LEAD_TIME_MINUTES,
                requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull
        @Min(UserPreference.MIN_REMINDER_LEAD_TIME_MINUTES)
        @Max(UserPreference.MAX_REMINDER_LEAD_TIME_MINUTES)
        Integer minutes) {
}
