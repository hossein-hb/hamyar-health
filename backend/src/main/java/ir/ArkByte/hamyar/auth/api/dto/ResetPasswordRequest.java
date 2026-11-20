package ir.ArkByte.hamyar.auth.api.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * Body of the last step of the password reset: the address, the token of the matching code and the
 * new password.
 */
public record ResetPasswordRequest(
        @NotBlank @Email @Size(max = 254) String email,
        @NotBlank String token,
        @NotBlank @Size(max = 72)
        @Pattern(regexp = "^(?=.*[A-Za-z])(?=.*[0-9]).{8,72}$",
                message = "must be at least 8 characters and contain a letter and a digit")
        String newPassword) {
}
