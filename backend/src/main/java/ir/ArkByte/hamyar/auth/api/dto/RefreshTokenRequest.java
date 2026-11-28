package ir.ArkByte.hamyar.auth.api.dto;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * Body of POST /auth/refresh (API 2.1.3). The presented token is rotated.
 *
 * <p>The body is optional: a browser sends the token in the HttpOnly refresh cookie instead, and
 * one supplied in the body takes precedence.</p>
 */
@Schema(description = "Body of `POST /auth/refresh`. Optional: a browser sends the token in the "
        + "HttpOnly `hamyar_refresh_token` cookie instead, and a token in the body takes precedence.")
public record RefreshTokenRequest(
        @Schema(description = "Refresh token to rotate. Never returned in a response body; it is "
                + "only ever a cookie or this request field.",
                requiredMode = Schema.RequiredMode.NOT_REQUIRED, accessMode = Schema.AccessMode.WRITE_ONLY)
        String refreshToken) {
}
