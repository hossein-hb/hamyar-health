package ir.ArkByte.hamyar.user.api.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import ir.ArkByte.hamyar.user.domain.FontSize;

/** UI, accessibility and reminder preferences (API 2.1.7, ERD D28). */
@Schema(description = "UI, accessibility and reminder preferences (ERD D28).")
public record UserPreferencesResponse(
        @Schema(description = "Preferred font size.", example = "LARGE",
                requiredMode = Schema.RequiredMode.REQUIRED)
        FontSize fontSize,
        @Schema(description = "Simplified layout with fewer controls.", example = "true",
                requiredMode = Schema.RequiredMode.REQUIRED)
        boolean simpleMode,
        @Schema(description = "Whether lists and reminders may be read aloud.", example = "false",
                requiredMode = Schema.RequiredMode.REQUIRED)
        boolean voiceEnabled,
        @Schema(description = "High-contrast colour scheme.", example = "true",
                requiredMode = Schema.RequiredMode.REQUIRED)
        boolean highContrast,
        @Schema(description = "How many minutes before an appointment its reminder fires "
                + "(5 to 1440).", example = "60", requiredMode = Schema.RequiredMode.REQUIRED)
        int reminderLeadTimeMinutes) {
}
