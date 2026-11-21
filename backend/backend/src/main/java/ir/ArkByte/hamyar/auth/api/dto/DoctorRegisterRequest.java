package ir.ArkByte.hamyar.auth.api.dto;

import java.math.BigDecimal;
import java.time.LocalDate;

import com.fasterxml.jackson.annotation.JsonIgnore;
import ir.ArkByte.hamyar.doctor.api.dto.AddressRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Past;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * Body of POST /auth/doctor/register (API 3.1.1). The role is always DOCTOR and is not part of the
 * body; the profile is created with verificationStatus PENDING (ERD D31).
 */
public record DoctorRegisterRequest(
        @NotBlank @Email @Size(max = 254) String email,
        @NotBlank @Size(max = 72)
        @Pattern(regexp = "^(?=.*[A-Za-z])(?=.*[0-9]).{8,72}$",
                message = "must be at least 8 characters and contain a letter and a digit")
        String password,
        @NotBlank @Size(max = 100) String fullName,
        @NotBlank @Pattern(regexp = "^[0-9\u06F0-\u06F9\u0660-\u0669]{10}$",
                message = "must be exactly 10 digits (Persian or Arabic-Indic digits allowed)")
        String nationalId,
        @Pattern(regexp = "^0\\d{10}$") String phone,
        @Past LocalDate birthDate,
        @NotNull Integer specialtyId,
        @NotBlank @Size(min = 5, max = 20) String licenseNumber,
        @Size(max = 2000) String bio,
        String clinicAddress,
        @DecimalMin("-90.0") @DecimalMax("90.0") BigDecimal latitude,
        @DecimalMin("-180.0") @DecimalMax("180.0") BigDecimal longitude,
        @Valid AddressRequest address,
        @NotBlank(message = "the token of the verified e-mail is required") String signupToken) {

    /** Latitude and longitude must be supplied together or not at all (ERD D17). */
    @AssertTrue(message = "latitude and longitude must be provided together")
    @JsonIgnore
    public boolean isCoordinatesComplete() {
        return (latitude == null) == (longitude == null);
    }
}
