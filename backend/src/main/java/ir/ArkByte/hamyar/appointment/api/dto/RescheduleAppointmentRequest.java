package ir.ArkByte.hamyar.appointment.api.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import ir.ArkByte.hamyar.appointment.domain.ConsultationType;
import jakarta.validation.constraints.NotNull;

/** Body of PATCH /appointments/{id}/reschedule (API 3.5.5). */
@Schema(description = "Body of `PATCH /appointments/{id}/reschedule`.")
public record RescheduleAppointmentRequest(
        @Schema(description = "New slot; it must still be open.", example = "350",
                requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull Long slotId,
        @Schema(description = "Requested delivery mode; defaults to the slot's single mode when "
                + "omitted.", example = "IN_PERSON", allowableValues = {"IN_PERSON", "VIRTUAL"},
                requiredMode = Schema.RequiredMode.NOT_REQUIRED)
        ConsultationType sessionType) {
}
