package ir.ArkByte.hamyar.auth.api.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * Body of the second step of registration and of the password reset: the address, the six-digit
 * code and the token returned by the first step.
 */
public record VerifyOtpRequest(
        @NotBlank @Email @Size(max = 254) String email,
        @NotBlank @Pattern(regexp = "^[0-9]{6}$", message = "must be the six-digit code") String code,
        @NotBlank String requestToken) {
}
