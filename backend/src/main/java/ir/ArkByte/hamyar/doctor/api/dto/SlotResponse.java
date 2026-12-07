package ir.ArkByte.hamyar.doctor.api.dto;

import java.time.Instant;

import com.fasterxml.jackson.annotation.JsonProperty;
import io.swagger.v3.oas.annotations.media.Schema;

import ir.ArkByte.hamyar.doctor.domain.SlotSessionType;

/** Public slot projection (API 3.4.4). The meetingUrl is never part of this DTO. */
@Schema(description = "Public slot projection. The meeting URL is never part of it.")
public record SlotResponse(
        @Schema(description = "Slot id, used to book.", example = "345",
                requiredMode = Schema.RequiredMode.REQUIRED)
        Long id,
        @Schema(description = "Start of the window (ISO-8601, UTC).",
                example = "2026-11-09T07:30:00Z", format = "date-time",
                requiredMode = Schema.RequiredMode.REQUIRED)
        Instant startAt,
        @Schema(description = "End of the window (ISO-8601, UTC).",
                example = "2026-11-09T08:00:00Z", format = "date-time",
                requiredMode = Schema.RequiredMode.REQUIRED)
        Instant endAt,
        @Schema(description = "Delivery modes this window accepts.", example = "BOTH",
                allowableValues = {"IN_PERSON", "VIRTUAL", "BOTH"},
                requiredMode = Schema.RequiredMode.REQUIRED)
        SlotSessionType sessionType,
        @Schema(description = "Clinic address for `IN_PERSON` and `BOTH` windows, null for "
                + "`VIRTUAL`.", example = "تهران، خیابان ولیعصر، پلاک ۱۰",
                requiredMode = Schema.RequiredMode.NOT_REQUIRED)
        String locationAddress,
        @Schema(description = "Whether the window can be booked right now; the same information as "
                + "`status == AVAILABLE`, kept for clients written before `status` existed.",
                example = "true", requiredMode = Schema.RequiredMode.REQUIRED)
        @JsonProperty("isBookable") boolean isBookable,
        @Schema(description = "Booking state of the window. `AVAILABLE` is the only bookable one; "
                + "`BOOKED`, `UNAVAILABLE` and `PAST` only explain why it is not.",
                example = "AVAILABLE",
                allowableValues = {"AVAILABLE", "BOOKED", "UNAVAILABLE", "PAST"},
                requiredMode = Schema.RequiredMode.REQUIRED)
        SlotStatus status) {
}
