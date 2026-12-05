package ir.ArkByte.hamyar.appointment.api.dto;

import java.time.Instant;

import io.swagger.v3.oas.annotations.media.Schema;

/** Time window of a slot inside previews and booking proposals (API 3.5.1, 3.6). */
@Schema(description = "Time window of a slot inside previews and booking proposals.")
public record SlotTimeResponse(
        @Schema(description = "Slot id.", example = "345", requiredMode = Schema.RequiredMode.REQUIRED)
        Long id,
        @Schema(description = "Start of the window (ISO-8601, UTC).",
                example = "2026-11-12T08:00:00Z", format = "date-time",
                requiredMode = Schema.RequiredMode.REQUIRED)
        Instant startAt,
        @Schema(description = "End of the window (ISO-8601, UTC).",
                example = "2026-11-12T08:30:00Z", format = "date-time",
                requiredMode = Schema.RequiredMode.REQUIRED)
        Instant endAt) {
}
