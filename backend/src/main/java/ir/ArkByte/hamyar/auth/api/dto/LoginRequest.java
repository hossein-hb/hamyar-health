package ir.ArkByte.hamyar.auth.api.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Body of POST /auth/login (API 2.1.2). The password is only length-checked here. */
@Schema(description = "Body of `POST /auth/login`. The password is only length-checked here; the "
        + "hash comparison happens in the service.")
public record LoginRequest(
        @Schema(description = "E-mail address of the account.", example = "ali@example.com",
                format = "email", maxLength = 254,
                requiredMode = Schema.RequiredMode.REQUIRED)
        @NotBlank @Email @Size(max = 254) String email,
        @Schema(description = "Account password.", example = "Secret1234", format = "password",
                maxLength = 72, requiredMode = Schema.RequiredMode.REQUIRED)
        @NotBlank @Size(max = 72) String password) {
}
