package ir.ArkByte.hamyar.appointment.api.dto;

import io.swagger.v3.oas.annotations.media.Schema;

/** Reference to a user involved in an appointment, such as its canceller (API 3.5). */
@Schema(description = "Reference to a user involved in an appointment, such as its canceller.")
public record PersonRefResponse(
        @Schema(description = "User id.", example = "41", requiredMode = Schema.RequiredMode.REQUIRED)
        Long id,
        @Schema(description = "User's full name.", example = "علی رضایی",
                requiredMode = Schema.RequiredMode.REQUIRED)
        String name) {
}
