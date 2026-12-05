package ir.ArkByte.hamyar.auth.api.dto;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * Body of POST /auth/logout (API 2.1.4). A null token means "revoke the current session's token";
 * the service resolves which one that is from the request context.
 */
@Schema(description = "Body of `POST /auth/logout`. Optional: without a token every live refresh "
        + "token of the caller is revoked.")
public record LogoutRequest(
        @Schema(description = "Refresh token to revoke. Omitted means \"every live token of this "
                + "account\".", requiredMode = Schema.RequiredMode.NOT_REQUIRED,
                accessMode = Schema.AccessMode.WRITE_ONLY)
        String refreshToken) {
}
