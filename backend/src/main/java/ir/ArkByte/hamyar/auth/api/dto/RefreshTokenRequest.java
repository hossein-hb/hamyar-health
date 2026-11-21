package ir.ArkByte.hamyar.auth.api.dto;

/**
 * Body of POST /auth/refresh (API 2.1.3). The presented token is rotated.
 *
 * <p>The body is optional: a browser sends the token in the HttpOnly refresh cookie instead, and
 * one supplied in the body takes precedence.</p>
 */
public record RefreshTokenRequest(
        String refreshToken) {
}
