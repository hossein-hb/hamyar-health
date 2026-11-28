package ir.ArkByte.hamyar.auth.api.dto;

import ir.ArkByte.hamyar.user.api.dto.UserSummaryResponse;

/** Result of register, login and refresh (API 2.1.1, 2.1.2, 2.1.3). */
public record AuthTokensResponse(
        UserSummaryResponse user,
        String accessToken,
        String tokenType,
        int expiresIn,
        String refreshToken) {
}
