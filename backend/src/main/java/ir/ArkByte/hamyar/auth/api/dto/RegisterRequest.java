package ir.ArkByte.hamyar.auth.api.dto;

import java.time.LocalDate;

import com.fasterxml.jackson.annotation.JsonIgnore;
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
 * digits; the service normalises them to ASCII before saving (ERD D15). Only PATIENT and ELDERLY
 * may self-register: doctors use 3.1.1 and family members are contacts, not accounts.
 */
public record RegisterRequest(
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
        @NotNull RoleName role,
        @Past LocalDate birthDate,
        @NotBlank(message = "the token of the verified e-mail is required") String signupToken) {

    /** Only PATIENT and ELDERLY are self-service roles. */
    @AssertTrue(message = "role must be PATIENT or ELDERLY")
    @JsonIgnore
    public boolean isSelfServiceRole() {
        return role == null || role == RoleName.PATIENT || role == RoleName.ELDERLY;
    }
}
