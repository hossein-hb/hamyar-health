package ir.ArkByte.hamyar.doctor.api.dto;

import java.math.BigDecimal;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;

/** Query parameters of GET /doctors/nearby (API 3.4.6). */
public record DoctorNearbyParams(
        BigDecimal lat,
        BigDecimal lng,
        @Min(1) @Max(100) Integer radiusKm) {
}
