package ir.ArkByte.hamyar.auth.api.dto;

import java.time.LocalDate;

import com.fasterxml.jackson.annotation.JsonIgnore;
import io.swagger.v3.oas.annotations.media.Schema;
import ir.ArkByte.hamyar.user.domain.RoleName;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Past;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * Body of POST /auth/register (API 2.1.1). The national ID accepts Persian and Arabic-Indic
 * digits; the service normalises them to ASCII before saving (ERD D15). Only PATIENT may
 * self-register: doctors use 3.1.1 with their own profile endpoint.
 */
@Schema(description = "Body of `POST /auth/register`: the patient account to create, authorised by "
        + "the sign-up token of the verified e-mail.")
public record RegisterRequest(

        @Schema(description = "E-mail address; it is the login name and must be unique. Stored in "
                + "lower case.", example = "ali@example.com", format = "email", maxLength = 254,
                requiredMode = Schema.RequiredMode.REQUIRED)
        @NotBlank @Email @Size(max = 254) String email,


        @Schema(description = "Password: at least 8 characters with one letter and one digit.",
                example = "Secret1234", format = "password", minLength = 8, maxLength = 72,
                requiredMode = Schema.RequiredMode.REQUIRED)
        @NotBlank @Size(max = 72)
        @Pattern(regexp = "^(?=.*[A-Za-z])(?=.*[0-9]).{8,72}$",
                message = "must be at least 8 characters and contain a letter and a digit")
        String password,


        @Schema(description = "Full name shown in the app.", example = "علی رضایی",
                maxLength = 100, requiredMode = Schema.RequiredMode.REQUIRED)
        @NotBlank @Size(max = 100) String fullName,


        @Schema(description = "Iranian national id, exactly 10 digits. Persian and Arabic-Indic "
                + "digits are accepted and normalised. It is unique and never returned by any "
                + "response.", example = "0012345678", pattern = "^[0-9]{10}$",
                requiredMode = Schema.RequiredMode.REQUIRED)
        @NotBlank @Pattern(regexp = "^[0-9\u06F0-\u06F9\u0660-\u0669]{10}$",
                message = "must be exactly 10 digits (Persian or Arabic-Indic digits allowed)")
        String nationalId,


        @Schema(description = "Optional Iranian mobile number, `0` followed by 10 digits.",
                example = "09121234567", pattern = "^0\\d{10}$",
                requiredMode = Schema.RequiredMode.NOT_REQUIRED)
        @Pattern(regexp = "^0\\d{10}$",
                message = "شماره تماس باید ۱۱ رقم و با ۰ شروع شود؛ مانند ۰۹۱۲۳۴۵۶۷۸۹") String phone,


        @Schema(description = "Self-service registration always creates a `PATIENT`; any other "
                + "value is rejected by validation. Doctors use `POST /auth/doctor/register`.",
                example = "PATIENT", allowableValues = {"PATIENT"},
                requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull RoleName role,


        @Schema(description = "Optional birth date in the past.", example = "1955-03-12",
                format = "date", requiredMode = Schema.RequiredMode.NOT_REQUIRED)
        @Past LocalDate birthDate,

        
        @Schema(description = "Token returned by `POST /auth/register/verify-code`. It is "
                + "consumed by this call and cannot be replayed.", example = "8f14e45fceea167a",
                requiredMode = Schema.RequiredMode.REQUIRED)
        @NotBlank(message = "the token of the verified e-mail is required") String signupToken) {

    /** Only PATIENT is a self-service role. */
    @AssertTrue(message = "role must be PATIENT")
    @JsonIgnore
    public boolean isSelfServiceRole() {
        return role == null || role == RoleName.PATIENT;
    }
}
