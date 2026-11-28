package ir.ArkByte.hamyar.appointment.api.dto;

import io.swagger.v3.oas.annotations.media.Schema;

/** Body of POST /voice-assistant/appointments/{proposalId}/confirm (API 3.6.4). */
@Schema(description = "Body of `POST /voice-assistant/appointments/{proposalId}/confirm`. The "
        + "body may be omitted entirely.")
public record ConfirmBookingProposalRequest(
        @Schema(description = "Whether the proposal's assessment summary is shared with the "
                + "doctor. Defaults to `false`.", example = "true",
                requiredMode = Schema.RequiredMode.NOT_REQUIRED)
        Boolean shareSummaryWithDoctor) {
}
