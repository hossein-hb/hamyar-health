package ir.ArkByte.hamyar.user.api.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import ir.ArkByte.hamyar.user.domain.FontSize;
import ir.ArkByte.hamyar.user.domain.UserPreference;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

/**
 * Body of PUT /users/me/preferences (API 2.1.8). A whole-object replacement of the editable
 * preferences, including how many minutes before an appointment its reminder should fire.
 */
@Schema(description = "Body of `PUT /users/me/preferences`: a whole-object replacement of the "
        + "editable preferences.")
public record UpdatePreferencesRequest(
        @Schema(description = "Preferred font size.", example = "LARGE", allowableValues = {
                "SMALL", "MEDIUM", "LARGE"}, requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull FontSize fontSize,
        @Schema(description = "Simplified layout with fewer controls.", example = "true",
                requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull Boolean simpleMode,
        @Schema(description = "Allow lists and reminders to be read aloud.", example = "false",
                requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull Boolean voiceEnabled,
        @Schema(description = "High-contrast colour scheme.", example = "true",
                requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull Boolean highContrast,
        @Schema(description = "Minutes between an appointment's reminder and its start "
                + "(5 to 1440; default 60).", example = "60", minimum = "5", maximum = "1440",
                requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull
        @Min(value = UserPreference.MIN_REMINDER_LEAD_TIME_MINUTES,
                message = "reminderLeadTimeMinutes must be at least 5")
        @Max(value = UserPreference.MAX_REMINDER_LEAD_TIME_MINUTES,
                message = "reminderLeadTimeMinutes must be at most 1440")
        Integer reminderLeadTimeMinutes) {
}
