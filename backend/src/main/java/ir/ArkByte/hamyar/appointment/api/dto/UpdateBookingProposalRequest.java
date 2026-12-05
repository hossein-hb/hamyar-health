package ir.ArkByte.hamyar.appointment.api.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import ir.ArkByte.hamyar.appointment.domain.ConsultationType;

/** Body of PUT /voice-assistant/appointments/{proposalId} (API 3.6.3). Null means unchanged. */
@Schema(description = "Body of `PUT /voice-assistant/appointments/{proposalId}`. Every field is "
        + "optional and `null` means unchanged.")
public record UpdateBookingProposalRequest(
        @Schema(description = "New doctor; `null` keeps the current one.", example = "13",
                requiredMode = Schema.RequiredMode.NOT_REQUIRED)
        Long doctorId,
        @Schema(description = "New slot; `null` keeps the current one.", example = "352",
                requiredMode = Schema.RequiredMode.NOT_REQUIRED)
        Long slotId,
        @Schema(description = "New delivery mode; `null` keeps the current one.",
                example = "VIRTUAL", allowableValues = {"IN_PERSON", "VIRTUAL"},
                requiredMode = Schema.RequiredMode.NOT_REQUIRED)
        ConsultationType sessionType) {
}
