package ir.ArkByte.hamyar.doctor.api.dto;

import java.math.BigDecimal;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;

/** Query parameters of GET /doctors/nearby (API 3.4.6). */
public record DoctorNearbyParams(
        @DecimalMin("-90.0") @DecimalMax("90.0") BigDecimal lat,
        @DecimalMin("-180.0") @DecimalMax("180.0") BigDecimal lng,
        @Min(1) @Max(100) Integer radiusKm) {
}
