package ir.ArkByte.hamyar.auth.api.dto;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * Body of POST /auth/logout (API 2.1.4). Supplying a refresh token revokes that refresh session;
 * omitting it revokes every session of the account.
 */
@Schema(description = "Body of `POST /auth/logout`. Optional: without a refresh token every live "
        + "access and refresh token of the caller is revoked.")
public record LogoutRequest(
        @Schema(description = "Refresh token to revoke. Omitted means every live session of this "
                + "account is revoked.", requiredMode = Schema.RequiredMode.NOT_REQUIRED,
                accessMode = Schema.AccessMode.WRITE_ONLY)
        String refreshToken) {
}
