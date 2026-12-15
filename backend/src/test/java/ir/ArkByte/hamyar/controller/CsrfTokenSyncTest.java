package ir.ArkByte.hamyar.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import com.jayway.jsonpath.JsonPath;

import ir.ArkByte.hamyar.auth.api.AuthController;
import ir.ArkByte.hamyar.auth.api.dto.AuthTokensResponse;
import ir.ArkByte.hamyar.auth.service.AuthCookieService;
import ir.ArkByte.hamyar.auth.service.AuthService;
import ir.ArkByte.hamyar.auth.service.JwtAccessTokenIssuer;
import ir.ArkByte.hamyar.user.api.UserController;
import ir.ArkByte.hamyar.user.api.dto.UserPreferencesResponse;
import ir.ArkByte.hamyar.user.api.dto.UserSummaryResponse;
import ir.ArkByte.hamyar.user.domain.FontSize;
import ir.ArkByte.hamyar.user.domain.RoleName;
import ir.ArkByte.hamyar.user.service.UserService;
import jakarta.servlet.http.Cookie;

/**
 * The CSRF cookie must survive the stateless JWT requests of a browser session: login, the
 * preferences read after login, a full-page reload that bootstraps and refreshes, and logout.
 *
 * <p>Before the stateless session strategy was fixed, {@code SessionManagementFilter} treated every
 * JWT-authenticated request as a new login and ran {@code CsrfAuthenticationStrategy}, which expired
 * the {@code XSRF-TOKEN} cookie. The next state-changing request then sent a header without a
 * matching cookie and answered {@code 403 AUTH-011}.</p>
 */
@WebMvcTest({AuthController.class, UserController.class})
@Import(AuthCookieService.class)
class CsrfTokenSyncTest extends WebMvcTestSupport {

    private static final String ACCESS_VALUE = "access-cookie-token";
    private static final String REFRESH_VALUE = "refresh-cookie-token";

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private AuthService authService;

    @MockitoBean
    private UserService userService;

    private AuthTokensResponse tokens() {
        return new AuthTokensResponse(new UserSummaryResponse(USER_ID, RoleName.PATIENT,
                "علی رضایی", "ali@example.com"), ACCESS_VALUE, "Bearer", 900, REFRESH_VALUE);
    }

    private Cookie bootstrapCookie() throws Exception {
        MvcResult result = mockMvc.perform(get("/auth/csrf"))
                .andExpect(status().isOk())
                .andReturn();
        return result.getResponse().getCookie("XSRF-TOKEN");
    }

    private static String tokenOf(MvcResult result) throws Exception {
        return JsonPath.read(result.getResponse().getContentAsString(), "$.token");
    }

    private static List<String> setCookies(MvcResult result) {
        return result.getResponse().getHeaders("Set-Cookie");
    }

    private void authenticateWithAccessCookie() {
        when(accessTokenIssuer.verify(eq(ACCESS_VALUE), any())).thenReturn(Optional.of(
                new JwtAccessTokenIssuer.TokenClaims(USER_ID, RoleName.PATIENT,
                        NOW.plusSeconds(900))));
    }

    private static void assertNoCsrfCookieCleared(MvcResult result) {
        assertThat(setCookies(result)).noneMatch(cookie -> cookie.startsWith("XSRF-TOKEN="));
    }

    @Test
    @DisplayName("authenticated GET after login does not expire the XSRF cookie")
    void authenticatedReadKeepsCsrfCookie() throws Exception {
        when(userService.preferences(USER_ID)).thenReturn(
                new UserPreferencesResponse(FontSize.MEDIUM, false, false, false, 60));
        authenticateWithAccessCookie();
        Cookie csrfCookie = bootstrapCookie();

        MvcResult result = mockMvc.perform(get("/users/me/preferences")
                        .cookie(new Cookie("hamyar_access_token", ACCESS_VALUE), csrfCookie))
                .andExpect(status().isOk())
                .andReturn();

        assertNoCsrfCookieCleared(result);
    }

    @Test
    @DisplayName("login, reload refresh, cookie rebootstrap and logout reuse the same CSRF token")
    void csrfTokenSurvivesLoginRefreshAndLogout() throws Exception {
        when(authService.login(any())).thenReturn(tokens());
        when(authService.refresh(any())).thenReturn(tokens());
        authenticateWithAccessCookie();

        // 1. The login page bootstraps the pair.
        MvcResult bootstrap = mockMvc.perform(get("/auth/csrf"))
                .andExpect(status().isOk())
                .andReturn();
        String token = tokenOf(bootstrap);
        Cookie csrfCookie = bootstrap.getResponse().getCookie("XSRF-TOKEN");
        assertThat(csrfCookie).isNotNull();
        assertThat(csrfCookie.getValue()).isEqualTo(token);

        // 2. Login with the cookie and matching header; it does not clear or rotate the pair.
        MvcResult login = mockMvc.perform(post("/auth/login")
                        .cookie(csrfCookie)
                        .header("X-XSRF-TOKEN", token)
                        .contentType(org.springframework.http.MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"ali@example.com\",\"password\":\"Secret1234\"}"))
                .andExpect(status().isOk())
                .andReturn();
        assertNoCsrfCookieCleared(login);
        Cookie accessCookie = login.getResponse().getCookie("hamyar_access_token");
        Cookie refreshCookie = login.getResponse().getCookie("hamyar_refresh_token");
        assertThat(accessCookie).isNotNull();
        assertThat(refreshCookie).isNotNull();

        // 3. A full-page reload bootstraps again with the valid access cookie in the browser.
        MvcResult reloadBootstrap = mockMvc.perform(get("/auth/csrf")
                        .cookie(new Cookie("hamyar_access_token", ACCESS_VALUE), csrfCookie))
                .andExpect(status().isOk())
                .andReturn();
        assertThat(tokenOf(reloadBootstrap)).isEqualTo(token);
        assertNoCsrfCookieCleared(reloadBootstrap);

        // 4. The refresh after reload still presents the same matching pair.
        MvcResult refresh = mockMvc.perform(post("/auth/refresh")
                        .cookie(new Cookie("hamyar_access_token", ACCESS_VALUE), refreshCookie,
                                csrfCookie)
                        .header("X-XSRF-TOKEN", token))
                .andExpect(status().isOk())
                .andReturn();
        assertNoCsrfCookieCleared(refresh);

        // 5. Clicking Logout with the same pair succeeds and clears the session cookies.
        MvcResult logout = mockMvc.perform(post("/auth/logout")
                        .cookie(new Cookie("hamyar_access_token", ACCESS_VALUE), refreshCookie,
                                csrfCookie)
                        .header("X-XSRF-TOKEN", token))
                .andExpect(status().isNoContent())
                .andReturn();
        assertThat(setCookies(logout))
                .anySatisfy(cookie -> assertThat(cookie)
                        .startsWith(AuthCookieService.ACCESS_COOKIE + "=;")
                        .contains("Path=/;", "Max-Age=0", "HttpOnly", "SameSite=Lax"))
                .anySatisfy(cookie -> assertThat(cookie)
                        .startsWith(AuthCookieService.REFRESH_COOKIE + "=;")
                        .contains("Path=/;", "Max-Age=0", "HttpOnly", "SameSite=Lax"));
        verify(authService).logout(eq(USER_ID), any(), eq(ACCESS_VALUE));
    }

    @Test
    @DisplayName("logout with a mismatched CSRF token is 403 AUTH-011 and never reaches the service")
    void logoutWithMismatchedTokenIsRejected() throws Exception {
        Cookie csrfCookie = bootstrapCookie();

        mockMvc.perform(post("/auth/logout")
                        .cookie(new Cookie("hamyar_access_token", ACCESS_VALUE), csrfCookie)
                        .header("X-XSRF-TOKEN", "different-token"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("AUTH-011"));

        verify(authService, never()).logout(any(), any(), any());
    }

    @Test
    @DisplayName("logout without any CSRF pair is 403 AUTH-011 and never reaches the service")
    void logoutWithoutCsrfIsRejected() throws Exception {
        mockMvc.perform(post("/auth/logout")
                        .cookie(new Cookie("hamyar_access_token", ACCESS_VALUE)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("AUTH-011"));

        verify(authService, never()).logout(any(), any(), any());
    }
}
