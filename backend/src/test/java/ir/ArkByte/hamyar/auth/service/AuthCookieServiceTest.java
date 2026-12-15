package ir.ArkByte.hamyar.auth.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;

import org.junit.jupiter.api.Test;
import org.springframework.http.ResponseCookie;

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

    @Test
    void bothCookiesUseTheRootPathSoTheBrowserSendsRefreshToApiAuth() {
        AuthCookieService cookies = new AuthCookieService(false, "Lax", Duration.ofDays(7));

        ResponseCookie access = find(cookies.issue(TOKENS), AuthCookieService.ACCESS_COOKIE);
        ResponseCookie refresh = find(cookies.issue(TOKENS), AuthCookieService.REFRESH_COOKIE);

        assertThat(access.getPath()).isEqualTo("/");
        assertThat(refresh.getPath()).isEqualTo("/");
        assertThat(refresh.isHttpOnly()).isTrue();
        assertThat(refresh.getSameSite()).isEqualTo("Lax");
        assertThat(refresh.isSecure()).isFalse();
        assertThat(access.getMaxAge()).isEqualTo(Duration.ofSeconds(900));
        assertThat(refresh.getMaxAge()).isEqualTo(Duration.ofDays(7));
    }

    @Test
    void logoutClearsBothCookiesOnTheSameRootPath() {
        AuthCookieService cookies = new AuthCookieService(false, "Lax", Duration.ofDays(7));

        assertThat(cookies.cleared()).hasSize(2).allSatisfy(cookie -> {
            assertThat(cookie.getPath()).isEqualTo("/");
            assertThat(cookie.getValue()).isEmpty();
            assertThat(cookie.getMaxAge()).isZero();
            assertThat(cookie.isHttpOnly()).isTrue();
            assertThat(cookie.getSameSite()).isEqualTo("Lax");
            assertThat(cookie.isSecure()).isFalse();
        });
        assertThat(find(cookies.cleared(), AuthCookieService.ACCESS_COOKIE).getPath()).isEqualTo("/");
        assertThat(find(cookies.cleared(), AuthCookieService.REFRESH_COOKIE).getPath()).isEqualTo("/");
    }

    @Test
    void productionLogoutClearsBothCookiesWithSecureHttpOnlyAndLax() {
        AuthCookieService cookies = new AuthCookieService(true, "Lax", Duration.ofDays(7));

        assertThat(cookies.cleared()).hasSize(2).allSatisfy(cookie -> {
            assertThat(cookie.getPath()).isEqualTo("/");
            assertThat(cookie.getMaxAge()).isZero();
            assertThat(cookie.isHttpOnly()).isTrue();
            assertThat(cookie.isSecure()).isTrue();
            assertThat(cookie.getSameSite()).isEqualTo("Lax");
        });
    }

    private static ResponseCookie find(java.util.List<ResponseCookie> cookies, String name) {
        return cookies.stream().filter(cookie -> cookie.getName().equals(name))
                .findFirst().orElseThrow();
    }
}
