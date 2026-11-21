package ir.ArkByte.hamyar.user.api.dto;

import ir.ArkByte.hamyar.user.domain.FontSize;
import jakarta.validation.constraints.NotNull;

/** Body of PUT /users/me/preferences (API 2.1.8). A whole-object replacement of the four fields. */
public record UpdatePreferencesRequest(
        @NotNull FontSize fontSize,
        @NotNull Boolean simpleMode,
        @NotNull Boolean voiceEnabled,
        @NotNull Boolean highContrast) {
}
