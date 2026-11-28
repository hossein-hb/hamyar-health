package ir.ArkByte.hamyar.user.api.dto;

import ir.ArkByte.hamyar.user.domain.FontSize;
import ir.ArkByte.hamyar.user.domain.UserPreference;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

/**
 * Body of PUT /users/me/preferences (API 2.1.8). A whole-object replacement of the editable
 * preferences, including how many minutes before an appointment its reminder should fire.
 */
public record UpdatePreferencesRequest(
        @NotNull FontSize fontSize,
        @NotNull Boolean simpleMode,
        @NotNull Boolean voiceEnabled,
        @NotNull Boolean highContrast,
        @NotNull
        @Min(value = UserPreference.MIN_REMINDER_LEAD_TIME_MINUTES,
                message = "reminderLeadTimeMinutes must be at least 5")
        @Max(value = UserPreference.MAX_REMINDER_LEAD_TIME_MINUTES,
                message = "reminderLeadTimeMinutes must be at most 1440")
        Integer reminderLeadTimeMinutes) {
}
