package ir.ArkByte.hamyar.auth.api.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * Body of the last step of the password reset: the address, the token of the matching code and the
 * new password.
 */
@Schema(description = "Body of `POST /auth/password/reset`, the last step of the password reset.")
public record ResetPasswordRequest(
        @Schema(description = "Address of the account whose password is reset.",
                example = "ali@example.com", format = "email", maxLength = 254,
                requiredMode = Schema.RequiredMode.REQUIRED)
        @NotBlank @Email @Size(max = 254) String email,
        @Schema(description = "`token` returned by `POST /auth/password/verify-code`.",
                example = "8f14e45fceea167a", requiredMode = Schema.RequiredMode.REQUIRED)
        @NotBlank String token,
        @Schema(description = "New password: at least 8 characters with one letter and one digit.",
                example = "Secret1234", format = "password", minLength = 8, maxLength = 72,
                requiredMode = Schema.RequiredMode.REQUIRED)
        @NotBlank @Size(max = 72)
        @Pattern(regexp = "^(?=.*[A-Za-z])(?=.*[0-9]).{8,72}$",
                message = "must be at least 8 characters and contain a letter and a digit")
        String newPassword) {
}
