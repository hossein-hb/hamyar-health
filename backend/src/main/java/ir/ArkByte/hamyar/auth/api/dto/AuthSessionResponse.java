package ir.ArkByte.hamyar.auth.api.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import ir.ArkByte.hamyar.user.api.dto.UserSummaryResponse;

/**
 * Result of register, login and refresh (API 2.1.1, 2.1.2, 2.1.3).
 *
 * <p>The access and refresh tokens are not part of this body: they travel as HttpOnly cookies.
 * The profile, the token type and the access-token lifetime are still reported so the front end
 * knows who signed in and when the session has to be refreshed.</p>
 */
@Schema(description = "Result of register, login and refresh. The tokens are not part of the body: "
        + "they travel as the HttpOnly cookies `hamyar_access_token` and `hamyar_refresh_token`.")
public record AuthSessionResponse(
        @Schema(description = "Who is signed in.", requiredMode = Schema.RequiredMode.REQUIRED)
        UserSummaryResponse user,
        @Schema(description = "Always `Bearer`; the token itself is in the cookie.", example = "Bearer",
                requiredMode = Schema.RequiredMode.REQUIRED)
        String tokenType,
        @Schema(description = "Access-token lifetime in seconds (900).", example = "900",
                requiredMode = Schema.RequiredMode.REQUIRED)
        int expiresIn) {
}
