package ir.ArkByte.hamyar.location.api.dto;

/** One entry of GET /locations/provinces/{id}/cities. */
import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "One city of a province.")
public record CityResponse(
        @Schema(description = "City id, used in the structured address.", example = "12",
                requiredMode = Schema.RequiredMode.REQUIRED)
        Long id,
        @Schema(description = "City name.", example = "تهران", requiredMode = Schema.RequiredMode.REQUIRED)
        String name,
        @Schema(description = "Id of the province the city belongs to.", example = "1",
                requiredMode = Schema.RequiredMode.REQUIRED)
        Long provinceId) {
}
