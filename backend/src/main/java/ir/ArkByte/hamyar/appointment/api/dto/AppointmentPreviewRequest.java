package ir.ArkByte.hamyar.appointment.api.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import ir.ArkByte.hamyar.appointment.domain.ConsultationType;
import jakarta.validation.constraints.NotNull;

/** Body of POST /appointments/preview (API 3.5.1). */
@Schema(description = "Body of `POST /appointments/preview`. Nothing is persisted.")
public record AppointmentPreviewRequest(
        @Schema(description = "Doctor whose slot is being previewed.", example = "12",
                requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull Long doctorId,
        @Schema(description = "Slot selected by the patient.", example = "345",
                requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull Long slotId,
        @Schema(description = "Requested delivery mode; defaults to the slot's single mode when "
                + "omitted.", example = "VIRTUAL", allowableValues = {"IN_PERSON", "VIRTUAL"},
                requiredMode = Schema.RequiredMode.NOT_REQUIRED)
        ConsultationType sessionType) {
}
