package ir.ArkByte.hamyar.reminder.api.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

/**
 * Body of {@code PATCH /reminders/{id}/lead-time}: whether the reminder is on, and how long before
 * its appointment it fires, given as hours + minutes (for example 1 hour and 20 minutes).
 *
 * <p>The hour and the minute are independent fields; the minute is a real minute part (0…59) and
 * the total must stay inside the range of the account preference ({@code reminderLeadTimeMinutes}),
 * so a per-reminder value can never be broader than the general setting.</p>
 */
@Schema(description = "The reminder's switch and its time before the appointment, as hours + minutes.")
public record UpdateReminderLeadTimeRequest(
        @Schema(description = "`true` sends the reminder at its time; `false` keeps the settings but "
                + "never sends. Switching it off stores the `DISMISSED` state.",
                example = "true", requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull
        Boolean active,

        @Schema(description = "Hours of the offset before the appointment start.",
                example = "1", minimum = "0", maximum = "24",
                requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull
        @Min(0)
        @Max(24)
        Integer hours,

        @Schema(description = "Minutes of the offset, added to the hours.",
                example = "20", minimum = "0", maximum = "59",
                requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull
        @Min(0)
        @Max(59)
        Integer minutes) {

    /** Total offset in minutes; the service keeps it inside the account preference range. */
    public int totalMinutes() {
        return (hours == null ? 0 : hours) * 60 + (minutes == null ? 0 : minutes);
    }
}
