package ir.ArkByte.hamyar.appointment.api.dto;

import io.swagger.v3.oas.annotations.media.Schema;

/** Patient identity shown to the doctor of an appointment (API 3.5). */
@Schema(description = "Patient identity shown to the doctor of an appointment.")
public record PatientSummaryResponse(
        @Schema(description = "Patient's user id.", example = "41",
                requiredMode = Schema.RequiredMode.REQUIRED)
        Long id,
        @Schema(description = "Patient's full name.", example = "علی رضایی",
                requiredMode = Schema.RequiredMode.REQUIRED)
        String name) {
}
