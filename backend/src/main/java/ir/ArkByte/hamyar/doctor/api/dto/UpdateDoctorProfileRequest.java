package ir.ArkByte.hamyar.doctor.api.dto;

import java.math.BigDecimal;

import com.fasterxml.jackson.annotation.JsonIgnore;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** Body of PUT /doctors/me/profile (API 3.4.8). Coordinates are both-or-neither. */
@Schema(description = "Body of `PUT /doctors/me/profile`: the editable part of the doctor profile.")
public record UpdateDoctorProfileRequest(
        @Schema(description = "Id of an existing specialty.", example = "4",
                requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull Integer specialtyId,
        @Schema(description = "Professional biography; null clears it.",
                example = "متخصص قلب و عروق، ۱۵ سال سابقه", maxLength = 2000,
                requiredMode = Schema.RequiredMode.NOT_REQUIRED)
        @Size(max = 2000) String bio,
        @Schema(description = "Legacy single-line clinic address; null clears it.",
                example = "تهران، خیابان ولیعصر، پلاک ۱۰",
                requiredMode = Schema.RequiredMode.NOT_REQUIRED)
        String clinicAddress,
        @Schema(description = "Clinic latitude, supplied together with `longitude`.",
                example = "35.7000", requiredMode = Schema.RequiredMode.NOT_REQUIRED)
        @DecimalMin("-90.0") @DecimalMax("90.0") BigDecimal latitude,
        @Schema(description = "Clinic longitude, supplied together with `latitude`.",
                example = "51.4000", requiredMode = Schema.RequiredMode.NOT_REQUIRED)
        @DecimalMin("-180.0") @DecimalMax("180.0") BigDecimal longitude,
        @Schema(description = "Whether the doctor accepts new bookings.", example = "true",
                requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull Boolean isAcceptingBookings,
        @Schema(description = "Structured clinic address; null leaves it unchanged.",
                requiredMode = Schema.RequiredMode.NOT_REQUIRED)
        @Valid AddressRequest address) {

    /** Latitude and longitude must be supplied together or not at all (ERD D17). */
    @AssertTrue(message = "latitude and longitude must be provided together")
    @JsonIgnore
    public boolean isCoordinatesComplete() {
        return (latitude == null) == (longitude == null);
    }
}
