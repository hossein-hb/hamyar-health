package ir.ArkByte.hamyar.doctor.api.dto;

/** One medical specialty (API 3.4.1). */
import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "One medical specialty.")
public record SpecialtyResponse(
        @Schema(description = "Specialty id, used in search filters and doctor registration.",
                example = "4", requiredMode = Schema.RequiredMode.REQUIRED)
        Integer id,
        @Schema(description = "Specialty name.", example = "قلب و عروق",
                requiredMode = Schema.RequiredMode.REQUIRED)
        String name) {
}
