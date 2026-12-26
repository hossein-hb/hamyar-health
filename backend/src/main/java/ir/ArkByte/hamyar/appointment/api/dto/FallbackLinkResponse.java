package ir.ArkByte.hamyar.appointment.api.dto;

import java.time.Instant;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * Shared fallback link of one virtual appointment, returned to both parties of the appointment.
 * The URL and its expiration are the exact values persisted on the virtual session.
 */
@Schema(description = "Shared fallback link of one virtual appointment, returned to both parties "
        + "of the appointment. The URL and its expiration are the exact persisted values.")
public record FallbackLinkResponse(
        @Schema(description = "Appointment id.", example = "501",
                requiredMode = Schema.RequiredMode.REQUIRED)
        Long appointmentId,
        @Schema(description = "Persisted Google Meet URL.", example = "https://meet.google.com/abc-defg-hij",
                format = "uri", maxLength = 500, requiredMode = Schema.RequiredMode.REQUIRED)
        String url,
        @Schema(description = "Instant after which the link is expired (ISO-8601, UTC).",
                example = "2026-11-12T08:40:00Z", format = "date-time",
                requiredMode = Schema.RequiredMode.REQUIRED)
        Instant expiresAt) {
}
