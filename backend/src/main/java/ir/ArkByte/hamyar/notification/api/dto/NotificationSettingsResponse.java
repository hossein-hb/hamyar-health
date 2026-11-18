package ir.ArkByte.hamyar.notification.api.dto;

import java.time.Instant;

import com.fasterxml.jackson.annotation.JsonProperty;

import ir.ArkByte.hamyar.notification.domain.NotificationChannel;

/** Consent and delivery settings of one family contact (API 3.3). */
public record NotificationSettingsResponse(
        NotificationChannel channel,
        @JsonProperty("isEnabled") boolean isEnabled,
        Instant consentGivenAt,
        Instant consentRevokedAt,
        boolean notifyReminders,
        boolean notifyAppointments,
        boolean includeDetails) {
}
