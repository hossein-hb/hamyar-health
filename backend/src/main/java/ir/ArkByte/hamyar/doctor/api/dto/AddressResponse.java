package ir.ArkByte.hamyar.doctor.api.dto;

import java.math.BigDecimal;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * Structured address of a doctor (phase 3.5), additive next to the legacy {@code clinicAddress}.
 *
 * @param province province name, or null when the address has no city
 * @param city     city name, or null when the legacy address could not be mapped
 */
@Schema(description = "Structured address of a doctor, additive next to the legacy "
        + "`clinicAddress`.")
public record AddressResponse(
        @Schema(description = "Province name, or null when the address has no city.",
                example = "تهران", requiredMode = Schema.RequiredMode.NOT_REQUIRED)
        String province,
        @Schema(description = "City name, or null when the legacy address could not be mapped.",
                example = "تهران", requiredMode = Schema.RequiredMode.NOT_REQUIRED)
        String city,
        @Schema(description = "District name.", example = "ونک",
                requiredMode = Schema.RequiredMode.NOT_REQUIRED)
        String district,
        @Schema(description = "Street and building.", example = "خیابان ولیعصر، پلاک ۱۰",
                requiredMode = Schema.RequiredMode.NOT_REQUIRED)
        String addressLine,
        @Schema(description = "Postal code, 10 digits.", example = "1234567890",
                requiredMode = Schema.RequiredMode.NOT_REQUIRED)
        String postalCode,
        @Schema(description = "Latitude, or null when the doctor published no coordinates.",
                example = "35.7000", requiredMode = Schema.RequiredMode.NOT_REQUIRED)
        BigDecimal lat,
        @Schema(description = "Longitude, or null when the doctor published no coordinates.",
                example = "51.4000", requiredMode = Schema.RequiredMode.NOT_REQUIRED)
        BigDecimal lng) {
}
