package ir.ArkByte.hamyar.auth.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;

import org.junit.jupiter.api.Test;

import ir.ArkByte.hamyar.auth.api.dto.AuthTokensResponse;
import ir.ArkByte.hamyar.user.domain.RoleName;
import ir.ArkByte.hamyar.user.api.dto.UserSummaryResponse;

class AuthCookieServiceTest {

    private static final AuthTokensResponse TOKENS = new AuthTokensResponse(
            new UserSummaryResponse(1L, RoleName.PATIENT, "Test User", "test@example.com"),
            "access-token", "Bearer", 900, "refresh-token");

    @Test
    void developmentCookiesStayHttpOnlyAndLaxWithoutSecure() {
        AuthCookieService cookies = new AuthCookieService(false, "Lax", Duration.ofDays(7));

        assertThat(cookies.issue(TOKENS)).hasSize(2).allSatisfy(cookie -> {
            assertThat(cookie.isHttpOnly()).isTrue();
            assertThat(cookie.isSecure()).isFalse();
            assertThat(cookie.getSameSite()).isEqualTo("Lax");
        });
    }

    @Test
    void productionCookiesAreSecureHttpOnlyAndLax() {
        AuthCookieService cookies = new AuthCookieService(true, "Lax", Duration.ofDays(7));

        assertThat(cookies.issue(TOKENS)).hasSize(2).allSatisfy(cookie -> {
            assertThat(cookie.isHttpOnly()).isTrue();
            assertThat(cookie.isSecure()).isTrue();
            assertThat(cookie.getSameSite()).isEqualTo("Lax");
        });
    }
}