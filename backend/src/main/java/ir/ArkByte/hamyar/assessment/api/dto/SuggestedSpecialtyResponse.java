package ir.ArkByte.hamyar.assessment.api.dto;

import io.swagger.v3.oas.annotations.media.Schema;

/** Specialty suggested by an assessment; the API names the id {@code specialtyId} (API 4.1). */
@Schema(description = "Specialty suggested by an assessment.")
public record SuggestedSpecialtyResponse(
        @Schema(description = "Specialty id.", example = "3",
                requiredMode = Schema.RequiredMode.REQUIRED)
        Integer specialtyId,
        @Schema(description = "Specialty name.", example = "داخلی",
                requiredMode = Schema.RequiredMode.REQUIRED)
        String name) {
}
