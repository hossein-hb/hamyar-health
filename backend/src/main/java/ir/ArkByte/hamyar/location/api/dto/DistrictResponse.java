package ir.ArkByte.hamyar.location.api.dto;

/** One entry of GET /locations/cities/{id}/districts. */
import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "One district name available as a doctor filter.")
public record DistrictResponse(
        @Schema(description = "District name.", example = "ونک", requiredMode = Schema.RequiredMode.REQUIRED)
        String name) {
}
