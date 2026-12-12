package ir.ArkByte.hamyar.appointment.api.dto;

import java.time.Instant;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * Everything the browser needs to enter the JaaS room of one visit, and nothing else: the host, the
 * App ID, the room, one short-lived signed token and its expiry.
 *
 * <p>Never carries the private key, the API key id, the moderator flag or any personal data.</p>
 */
@Schema(description = "JaaS meeting data of one visit. It carries only what the browser SDK needs: "
        + "the host, the App ID, the room, one short-lived token and its expiry.")
public record SessionMeetingResponse(
        @Schema(description = "JaaS host the browser SDK connects to.", example = "8x8.vc",
                requiredMode = Schema.RequiredMode.REQUIRED)
        String domain,
        @Schema(description = "JaaS App ID the token was signed for.",
                example = "vpaas-magic-cookie-1fc542a3e4414a44b2611668195e2bfe",
                requiredMode = Schema.RequiredMode.REQUIRED)
        String appId,
        @Schema(description = "Room of this visit. Never a wildcard and never chosen by the "
                + "client.", example = "hamyar-4f4910c3a94b4f6e8d1f0b2c3d4e5f60",
                requiredMode = Schema.RequiredMode.REQUIRED)
        String room,
        @Schema(description = "Signed RS256 token, scoped to this room and to the calling party.",
                requiredMode = Schema.RequiredMode.REQUIRED)
        String token,
        @Schema(description = "Moment the token stops being accepted (ISO-8601, UTC).",
                example = "2026-11-12T08:40:00Z", format = "date-time",
                requiredMode = Schema.RequiredMode.REQUIRED)
        Instant expiresAt) {
}
