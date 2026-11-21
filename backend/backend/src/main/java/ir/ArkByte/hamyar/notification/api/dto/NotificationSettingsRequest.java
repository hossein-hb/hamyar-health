package ir.ArkByte.hamyar.notification.api.dto;

import com.fasterxml.jackson.annotation.JsonProperty;

import ir.ArkByte.hamyar.notification.domain.NotificationChannel;
import jakarta.validation.constraints.NotNull;

/**
 * Settings nested in the contact bodies (API 3.3.4, 3.3.6). Consent is the act of enabling the
 * contact (ERD D4), so there is no {@code consentGiven} component.
 */
public record NotificationSettingsRequest(
        @NotNull NotificationChannel channel,
        @NotNull @JsonProperty("isEnabled") Boolean isEnabled,
        @NotNull Boolean notifyReminders,
        @NotNull Boolean notifyAppointments,
        @NotNull Boolean includeDetails) {
}
