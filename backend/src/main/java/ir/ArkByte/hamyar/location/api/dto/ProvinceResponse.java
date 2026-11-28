package ir.ArkByte.hamyar.location.api.dto;

/** One entry of GET /locations/provinces. */
import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "One province of the geography reference.")
public record ProvinceResponse(
        @Schema(description = "Province id.", example = "1", requiredMode = Schema.RequiredMode.REQUIRED)
        Long id,
        @Schema(description = "Province name.", example = "تهران", requiredMode = Schema.RequiredMode.REQUIRED)
        String name,
        @Schema(description = "Short code of the province.", example = "THR",
                requiredMode = Schema.RequiredMode.REQUIRED)
        String code) {
}
