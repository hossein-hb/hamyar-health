package ir.ArkByte.hamyar.doctor.api.dto;

import java.math.BigDecimal;

import com.fasterxml.jackson.annotation.JsonProperty;
import io.swagger.v3.oas.annotations.media.Schema;

/**
 * Structured address of a doctor, additive next to the legacy {@code clinicAddress}. Extended in
 * stage 1 with the own-list fields ({@code id}, {@code label}, {@code phone}, {@code isPrimary},
 * {@code cityId}).
 *
 * @param province province name, or null when the address has no city
 * @param city     city name, or null when the legacy address could not be mapped
 */
@Schema(description = "Structured address of a doctor, additive next to the legacy "
        + "`clinicAddress`.")
public record AddressResponse(
        @Schema(description = "Address id; used by the slot endpoints in a later stage.",
                example = "7", requiredMode = Schema.RequiredMode.NOT_REQUIRED)
        Long id,
        @Schema(description = "Short label of the address.", example = "مطب اصلی",
                requiredMode = Schema.RequiredMode.NOT_REQUIRED)
        String label,
        @Schema(description = "Contact phone of the address.", example = "02188888888",
                requiredMode = Schema.RequiredMode.NOT_REQUIRED)
        String phone,
        @Schema(description = "Whether this is the primary address of the doctor.",
                example = "true", requiredMode = Schema.RequiredMode.REQUIRED)
        @JsonProperty("isPrimary") boolean isPrimary,
        @Schema(description = "City id, or null when the legacy address could not be mapped.",
                example = "12", requiredMode = Schema.RequiredMode.NOT_REQUIRED)
        Long cityId,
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
