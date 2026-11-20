package ir.ArkByte.hamyar.doctor.api.dto;

import java.math.BigDecimal;

import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.validation.Valid;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** Body of PUT /doctors/me/profile (API 3.4.8). Coordinates are both-or-neither. */
public record UpdateDoctorProfileRequest(
        @NotNull Integer specialtyId,
        @Size(max = 2000) String bio,
        String clinicAddress,
        @DecimalMin("-90.0") @DecimalMax("90.0") BigDecimal latitude,
        @DecimalMin("-180.0") @DecimalMax("180.0") BigDecimal longitude,
        @NotNull Boolean isAcceptingBookings,
        @Valid AddressRequest address) {

    /** Latitude and longitude must be supplied together or not at all (ERD D17). */
    @AssertTrue(message = "latitude and longitude must be provided together")
    @JsonIgnore
    public boolean isCoordinatesComplete() {
        return (latitude == null) == (longitude == null);
    }
}
