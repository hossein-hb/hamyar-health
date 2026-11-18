package ir.ArkByte.hamyar.user.api.dto;

import java.time.LocalDate;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Past;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** Body of PUT /users/me (API 2.1.6). Email and role are immutable. */
public record UpdateProfileRequest(
        @NotBlank @Size(max = 100) String fullName,
        @Pattern(regexp = "^0\\d{10}$") String phone,
        @Past LocalDate birthDate) {
}
