package ir.ArkByte.hamyar.auth.api.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Body of the first step of registration and of the password reset: the e-mail address only. */
@Schema(description = "Body of the first step of registration (`/auth/register/send-code`) and of "
        + "the password reset (`/auth/password/send-code`): the e-mail address only.")
public record SendOtpRequest(
        @Schema(description = "Address the six-digit code is mailed to.",
                example = "ali@example.com", format = "email", maxLength = 254,
                requiredMode = Schema.RequiredMode.REQUIRED)
        @NotBlank @Email @Size(max = 254) String email) {
}
