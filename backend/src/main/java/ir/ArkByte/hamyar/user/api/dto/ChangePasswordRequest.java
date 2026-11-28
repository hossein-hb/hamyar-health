package ir.ArkByte.hamyar.user.api.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * Body of PUT /users/me/password (API 3.1.2). The current password is only length-checked (the
 * service compares the hash); the new password must have 8 characters with a letter and a digit.
 */
@Schema(description = "Body of `PUT /users/me/password`.")
public record ChangePasswordRequest(
        @Schema(description = "Current password; it is compared against the stored hash.",
                example = "OldSecret1234", format = "password", maxLength = 72,
                requiredMode = Schema.RequiredMode.REQUIRED)
        @NotBlank @Size(max = 72) String currentPassword,
        @Schema(description = "New password: at least 8 characters with one letter and one digit.",
                example = "Secret1234", format = "password", minLength = 8, maxLength = 72,
                requiredMode = Schema.RequiredMode.REQUIRED)
        @NotBlank @Size(max = 72)
        @Pattern(regexp = "^(?=.*[A-Za-z])(?=.*[0-9]).{8,72}$",
                message = "must be at least 8 characters and contain a letter and a digit")
        String newPassword) {
}
