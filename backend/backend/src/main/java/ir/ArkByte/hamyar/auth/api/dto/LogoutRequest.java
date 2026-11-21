package ir.ArkByte.hamyar.auth.api.dto;

/**
 * Body of POST /auth/logout (API 2.1.4). A null token means "revoke the current session's token";
 * the service resolves which one that is from the request context.
 */
public record LogoutRequest(
        String refreshToken) {
}
