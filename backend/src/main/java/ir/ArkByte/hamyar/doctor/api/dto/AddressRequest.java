package ir.ArkByte.hamyar.doctor.api.dto;

import java.math.BigDecimal;

import com.fasterxml.jackson.annotation.JsonIgnore;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

/**
 * Structured doctor address sent by a doctor, embedded in the profile and registration bodies as
 * {@code address} and used as the body of the own-address CRUD endpoints.
 *
 * <p>{@code cityId} is validated against the {@code cities} table by the service; the postal code
 * accepts Persian and Arabic-Indic digits and is normalised to ASCII before it is stored.</p>
 */
@Schema(description = "Structured doctor address: embedded in the doctor profile and registration "
        + "bodies as `address`, and the body of the own-address endpoints.")
public record AddressRequest(
        @Schema(description = "Optional short label of this address, for example `مطب اصلی`.",
                example = "مطب اصلی", maxLength = 80,
                requiredMode = Schema.RequiredMode.NOT_REQUIRED)
        @Size(max = 80) String label,
        @Schema(description = "Optional contact phone of this address.", example = "02188888888",
                maxLength = 20, requiredMode = Schema.RequiredMode.NOT_REQUIRED)
        @Size(max = 20) String phone,
        @Schema(description = "Id of an existing city; `GET /locations/provinces/{id}/cities` lists "
                + "them. Required for new addresses.",
                example = "12", requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull @Positive Long cityId,
        @Schema(description = "District name inside the city, used by the district filter.",
                example = "ونک", maxLength = 80, requiredMode = Schema.RequiredMode.NOT_REQUIRED)
        @Size(max = 80) String district,
        @Schema(description = "Street and building of the clinic.",
                example = "خیابان ولیعصر، پلاک ۱۰", maxLength = 255,
                requiredMode = Schema.RequiredMode.NOT_REQUIRED)
        @Size(max = 255) String addressLine,
        @Schema(description = "Iranian postal code, exactly 10 digits; Persian and Arabic-Indic "
                + "digits are normalised.", example = "1234567890", pattern = "^[0-9]{10}$",
                requiredMode = Schema.RequiredMode.NOT_REQUIRED)
        @Pattern(regexp = "^[0-9\\u06F0-\\u06F9\\u0660-\\u0669]{10}$",
                message = "postalCode must be exactly 10 digits (Persian or Arabic-Indic allowed)")
        String postalCode,
        @Schema(description = "Latitude, supplied together with `lng`.", example = "35.7000",
                requiredMode = Schema.RequiredMode.NOT_REQUIRED)
        @DecimalMin("-90.0") @DecimalMax("90.0") BigDecimal lat,
        @Schema(description = "Longitude, supplied together with `lat`.", example = "51.4000",
                requiredMode = Schema.RequiredMode.NOT_REQUIRED)
        @DecimalMin("-180.0") @DecimalMax("180.0") BigDecimal lng,
        @Schema(description = "Mark this address as the doctor's primary address; an existing "
                + "primary address of the same doctor is unset in the same transaction.",
                example = "true", requiredMode = Schema.RequiredMode.NOT_REQUIRED)
        Boolean isPrimary) {

    /** Latitude and longitude must be supplied together or not at all. */
    @AssertTrue(message = "lat and lng must be provided together")
    @JsonIgnore
    public boolean isCoordinatesComplete() {
        return (lat == null) == (lng == null);
    }
}
