package ir.ArkByte.hamyar.user.api.dto;

import ir.ArkByte.hamyar.user.domain.FontSize;

/** UI, accessibility and reminder preferences (API 2.1.7, ERD D28). */
public record UserPreferencesResponse(
        FontSize fontSize,
        boolean simpleMode,
        boolean voiceEnabled,
        boolean highContrast,
        int reminderLeadTimeMinutes) {
}
