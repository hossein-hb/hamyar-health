package ir.ArkByte.hamyar.auth.api.dto;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "CSRF token returned by `GET /auth/csrf`.")
public record CsrfTokenResponse(
        @Schema(description = "Send this value in the `X-XSRF-TOKEN` header for state-changing requests.",
                requiredMode = Schema.RequiredMode.REQUIRED)
        String token) {
}