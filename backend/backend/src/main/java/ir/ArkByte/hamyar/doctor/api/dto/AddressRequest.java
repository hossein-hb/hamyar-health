package ir.ArkByte.hamyar.doctor.api.dto;

import java.math.BigDecimal;

import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

/**
 * Structured clinic address sent by a doctor (phase 3.5), embedded in the profile and registration
 * bodies as {@code address}.
 *
 * <p>{@code cityId} is validated against the {@code cities} table by the service; the postal code
 * accepts Persian and Arabic-Indic digits and is normalised to ASCII before it is stored.</p>
 */
public record AddressRequest(
        @NotNull @Positive Long cityId,
        @Size(max = 80) String district,
        @Size(max = 255) String addressLine,
        @Pattern(regexp = "^[0-9\\u06F0-\\u06F9\\u0660-\\u0669]{10}$",
                message = "postalCode must be exactly 10 digits (Persian or Arabic-Indic allowed)")
        String postalCode,
        @DecimalMin("-90.0") @DecimalMax("90.0") BigDecimal lat,
        @DecimalMin("-180.0") @DecimalMax("180.0") BigDecimal lng) {

    /** Latitude and longitude must be supplied together or not at all. */
    @AssertTrue(message = "lat and lng must be provided together")
    @JsonIgnore
    public boolean isCoordinatesComplete() {
        return (lat == null) == (lng == null);
    }
}
