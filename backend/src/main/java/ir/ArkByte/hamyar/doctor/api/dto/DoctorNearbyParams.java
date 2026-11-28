package ir.ArkByte.hamyar.doctor.api.dto;

import java.math.BigDecimal;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;

/** Query parameters of GET /doctors/nearby (API 3.4.6). */
@Schema(description = "Query parameters of `GET /doctors/nearby`.")
public record DoctorNearbyParams(
        @Schema(description = "Latitude of the search point; required together with `lng`.",
                example = "35.7000", requiredMode = Schema.RequiredMode.NOT_REQUIRED)
        @DecimalMin("-90.0") @DecimalMax("90.0") BigDecimal lat,
        @Schema(description = "Longitude of the search point; required together with `lat`.",
                example = "51.4000", requiredMode = Schema.RequiredMode.NOT_REQUIRED)
        @DecimalMin("-180.0") @DecimalMax("180.0") BigDecimal lng,
        @Schema(description = "Search radius in kilometres (1 to 100); default 10.",
                example = "10", minimum = "1", maximum = "100",
                requiredMode = Schema.RequiredMode.NOT_REQUIRED)
        @Min(1) @Max(100) Integer radiusKm) {
}
