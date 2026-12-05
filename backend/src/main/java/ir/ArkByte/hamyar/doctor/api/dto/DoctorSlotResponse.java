package ir.ArkByte.hamyar.doctor.api.dto;

import java.time.Instant;

import com.fasterxml.jackson.annotation.JsonProperty;
import io.swagger.v3.oas.annotations.media.Schema;

import ir.ArkByte.hamyar.doctor.domain.SlotSessionType;

/** Slot owned by the logged-in doctor (API 3.4.11). */
@Schema(description = "Slot owned by the signed-in doctor; unlike the public projection it carries "
        + "the video room and the booking.")
public record DoctorSlotResponse(
        @Schema(description = "Slot id.", example = "345", requiredMode = Schema.RequiredMode.REQUIRED)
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
        @Schema(description = "Clinic address for `IN_PERSON` and `BOTH` windows.",
                example = "تهران، خیابان ولیعصر، پلاک ۱۰",
                requiredMode = Schema.RequiredMode.NOT_REQUIRED)
        String locationAddress,
        @Schema(description = "Whether a patient could book the window right now.", example = "true",
                requiredMode = Schema.RequiredMode.REQUIRED)
        @JsonProperty("isBookable") boolean isBookable,
        @Schema(description = "Video room URL; visible only to its doctor here and to the two "
                + "parties inside the session window.", example = "https://meet.jit.si/hamyar-345",
                requiredMode = Schema.RequiredMode.NOT_REQUIRED)
        String meetingUrl,
        @Schema(description = "Whether the doctor left the window open for new bookings.",
                example = "true", requiredMode = Schema.RequiredMode.REQUIRED)
        @JsonProperty("isOpen") boolean isOpen,
        @Schema(description = "Id of the active appointment holding the window, or null.",
                example = "501", requiredMode = Schema.RequiredMode.NOT_REQUIRED)
        Long bookedAppointmentId) {
}
