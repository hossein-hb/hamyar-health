package ir.ArkByte.hamyar.auth.api.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * Body of the second step of registration and of the password reset: the address, the six-digit
 * code and the token returned by the first step.
 */
@Schema(description = "Body of the second step of registration and of the password reset: the "
        + "address, the six-digit code and the request token of the first step.")
public record VerifyOtpRequest(
        @Schema(description = "Address the code was mailed to.", example = "ali@example.com",
                format = "email", maxLength = 254,
                requiredMode = Schema.RequiredMode.REQUIRED)
        @NotBlank @Email @Size(max = 254) String email,
        @Schema(description = "The six-digit code from the e-mail. It is never returned by any "
                + "endpoint.", example = "123456", pattern = "^[0-9]{6}$",
                requiredMode = Schema.RequiredMode.REQUIRED)
        @NotBlank @Pattern(regexp = "^[0-9]{6}$", message = "must be the six-digit code") String code,
        @Schema(description = "`token` returned by the send step; it must belong to the latest "
                + "send for this address.", example = "8f14e45fceea167a",
                requiredMode = Schema.RequiredMode.REQUIRED)
        @NotBlank String requestToken) {
}
