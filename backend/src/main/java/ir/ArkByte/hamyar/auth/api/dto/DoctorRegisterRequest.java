package ir.ArkByte.hamyar.auth.api.dto;

import java.math.BigDecimal;
import java.time.LocalDate;

import com.fasterxml.jackson.annotation.JsonIgnore;
import io.swagger.v3.oas.annotations.media.Schema;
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
@Schema(description = "Body of `POST /auth/doctor/register`: the doctor account and profile to "
        + "create. The role is always `DOCTOR` and the profile starts `PENDING`.")
public record DoctorRegisterRequest(
        @Schema(description = "E-mail address; it is the login name and must be unique.",
                example = "doctor@example.com", format = "email", maxLength = 254,
                requiredMode = Schema.RequiredMode.REQUIRED)
        @NotBlank @Email @Size(max = 254) String email,
        @Schema(description = "Password: at least 8 characters with one letter and one digit.",
                example = "Secret1234", format = "password", minLength = 8, maxLength = 72,
                requiredMode = Schema.RequiredMode.REQUIRED)
        @NotBlank @Size(max = 72)
        @Pattern(regexp = "^(?=.*[A-Za-z])(?=.*[0-9]).{8,72}$",
                message = "must be at least 8 characters and contain a letter and a digit")
        String password,
        @Schema(description = "Full name shown to patients.", example = "دکتر مریم احمدی",
                maxLength = 100, requiredMode = Schema.RequiredMode.REQUIRED)
        @NotBlank @Size(max = 100) String fullName,
        @Schema(description = "Iranian national id, exactly 10 digits; unique and never returned "
                + "by any response.", example = "0012345678", pattern = "^[0-9]{10}$",
                requiredMode = Schema.RequiredMode.REQUIRED)
        @NotBlank @Pattern(regexp = "^[0-9\u06F0-\u06F9\u0660-\u0669]{10}$",
                message = "must be exactly 10 digits (Persian or Arabic-Indic digits allowed)")
        String nationalId,
        @Schema(description = "Optional Iranian mobile number, `0` followed by 10 digits.",
                example = "09121234567", pattern = "^0\\d{10}$",
                requiredMode = Schema.RequiredMode.NOT_REQUIRED)
        @Pattern(regexp = "^0\\d{10}$",
                message = "شماره تماس باید ۱۱ رقم و با ۰ شروع شود؛ مانند ۰۹۱۲۳۴۵۶۷۸۹") String phone,
        @Schema(description = "Optional birth date in the past.", example = "1980-05-20",
                format = "date", requiredMode = Schema.RequiredMode.NOT_REQUIRED)
        @Past LocalDate birthDate,
        @Schema(description = "Id of an existing specialty; `GET /specialties` lists them.",
                example = "4", requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull Integer specialtyId,
        @Schema(description = "Medical license number, 5 to 20 characters and unique.",
                example = "123456", minLength = 5, maxLength = 20,
                requiredMode = Schema.RequiredMode.REQUIRED)
        @NotBlank @Pattern(regexp = "^[A-Za-z0-9-]{5,20}$",
                message = "شماره نظام پزشکی باید ۵ تا ۲۰ نویسه شامل حرف انگلیسی، رقم یا خط تیره باشد؛ مانند ۱۲۳۴۵۶")
        String licenseNumber,
        @Schema(description = "Optional professional biography shown on the public profile.",
                example = "متخصص قلب و عروق، ۱۵ سال سابقه", maxLength = 2000,
                requiredMode = Schema.RequiredMode.NOT_REQUIRED)
        @Size(max = 2000) String bio,
        @Schema(description = "Optional single-line clinic address; the structured `address` is "
                + "preferred and is what the location filters use.",
                example = "تهران، خیابان ولیعصر، پلاک ۱۰",
                requiredMode = Schema.RequiredMode.NOT_REQUIRED)
        String clinicAddress,
        @Schema(description = "Clinic latitude, supplied together with `longitude`.",
                example = "35.7000", requiredMode = Schema.RequiredMode.NOT_REQUIRED)
        @DecimalMin("-90.0") @DecimalMax("90.0") BigDecimal latitude,
        @Schema(description = "Clinic longitude, supplied together with `latitude`.",
                example = "51.4000", requiredMode = Schema.RequiredMode.NOT_REQUIRED)
        @DecimalMin("-180.0") @DecimalMax("180.0") BigDecimal longitude,
        @Schema(description = "Optional structured clinic address used by `GET /doctors/nearby` "
                + "and the province/city/district filters.",
                requiredMode = Schema.RequiredMode.NOT_REQUIRED)
        @Valid AddressRequest address,
        @Schema(description = "Token returned by `POST /auth/register/verify-code`; it is "
                + "consumed by this call.", example = "8f14e45fceea167a",
                requiredMode = Schema.RequiredMode.REQUIRED)
        @NotBlank(message = "the token of the verified e-mail is required") String signupToken) {

    /** Latitude and longitude must be supplied together or not at all (ERD D17). */
    @AssertTrue(message = "latitude and longitude must be provided together")
    @JsonIgnore
    public boolean isCoordinatesComplete() {
        return (latitude == null) == (longitude == null);
    }
}
