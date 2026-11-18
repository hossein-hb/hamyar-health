package ir.ArkByte.hamyar.auth.api.dto;

import jakarta.validation.constraints.NotBlank;

/** Body of POST /auth/refresh (API 2.1.3). The presented token is rotated. */
public record RefreshTokenRequest(
        @NotBlank String refreshToken) {
}
