package ir.ArkByte.hamyar.auth.api.dto;

import ir.ArkByte.hamyar.user.api.dto.UserSummaryResponse;

/**
 * Result of register, login and refresh (API 2.1.1, 2.1.2, 2.1.3).
 *
 * <p>The access and refresh tokens are not part of this body: they travel as HttpOnly cookies.
 * The profile, the token type and the access-token lifetime are still reported so the front end
 * knows who signed in and when the session has to be refreshed.</p>
 */
public record AuthSessionResponse(
        UserSummaryResponse user,
        String tokenType,
        int expiresIn) {
}
