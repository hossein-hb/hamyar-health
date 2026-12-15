package ir.ArkByte.hamyar.controller;

import static org.hamcrest.Matchers.containsString;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.Optional;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import com.jayway.jsonpath.JsonPath;

import ir.ArkByte.hamyar.auth.api.AuthController;
import ir.ArkByte.hamyar.auth.api.dto.AuthTokensResponse;
import ir.ArkByte.hamyar.auth.service.AuthCookieService;
import ir.ArkByte.hamyar.auth.service.AuthService;
import ir.ArkByte.hamyar.auth.service.JwtAccessTokenIssuer;
import ir.ArkByte.hamyar.user.api.dto.UserSummaryResponse;
import ir.ArkByte.hamyar.user.domain.RoleName;
import jakarta.servlet.http.Cookie;

/**
 * The CSRF contract of the API: the bootstrap endpoint, the double-submit pair (cookie plus
 * {@code X-XSRF-TOKEN}) and the rejection of every state-changing request that does not carry it.
 *
 * <p>CSRF is what keeps a third-party page from driving the browser's session cookies, so these
 * cases must answer {@code 403 AUTH-011} without ever reaching a service.</p>
 */
@WebMvcTest(AuthController.class)
@Import(AuthCookieService.class)
class CsrfProtectionTest extends WebMvcTestSupport {

    private static final String LOGIN_BODY =
            "{\"email\":\"ali@example.com\",\"password\":\"Secret1234\"}";

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private AuthService authService;

    private AuthTokensResponse tokens() {
        return new AuthTokensResponse(new UserSummaryResponse(42L, RoleName.PATIENT, "علی رضایی",
                "ali@example.com"), "access", "Bearer", 900, "refresh");
    }

    @Test
    @DisplayName("GET /auth/csrf needs no session and gives back the cookie that matches the token")
    void csrfBootstrapIsPublicAndConsistent() throws Exception {
        MvcResult result = mockMvc.perform(get("/auth/csrf"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.token").isNotEmpty())
                .andReturn();

        String token = JsonPath.read(result.getResponse().getContentAsString(), "$.token");
        Cookie cookie = result.getResponse().getCookie("XSRF-TOKEN");

        org.assertj.core.api.Assertions.assertThat(cookie).isNotNull();
        org.assertj.core.api.Assertions.assertThat(cookie.getValue()).isEqualTo(token);
        org.assertj.core.api.Assertions.assertThat(cookie.isHttpOnly()).isFalse();
        org.assertj.core.api.Assertions.assertThat(cookie.getPath()).isEqualTo("/");
        org.assertj.core.api.Assertions.assertThat(cookie.getAttribute("SameSite")).isEqualTo("Lax");
        org.assertj.core.api.Assertions.assertThat(cookie.getSecure()).isFalse();
    }

    @Test
    @DisplayName("a state-changing request without any CSRF token is 403 and never reaches the service")
    void missingTokenIsForbidden() throws Exception {
        mockMvc.perform(post("/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content(LOGIN_BODY))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("AUTH-011"))
                .andExpect(jsonPath("$.message", containsString("CSRF")));

        verify(authService, never()).login(any());
    }

    @Test
    @DisplayName("the cookie alone, without the header, is refused")
    void cookieWithoutHeaderIsForbidden() throws Exception {
        mockMvc.perform(post("/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .cookie(new Cookie("XSRF-TOKEN", CSRF_TOKEN))
                        .content(LOGIN_BODY))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("AUTH-011"));

        verify(authService, never()).login(any());
    }

    @Test
    @DisplayName("the header alone, without the cookie, is refused")
    void headerWithoutCookieIsForbidden() throws Exception {
        mockMvc.perform(post("/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .header("X-XSRF-TOKEN", CSRF_TOKEN)
                        .content(LOGIN_BODY))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("AUTH-011"));

        verify(authService, never()).login(any());
    }

    @Test
    @DisplayName("the pair issued by GET /auth/csrf lets the request through")
    void matchingPairIsAccepted() throws Exception {
        when(authService.login(any())).thenReturn(tokens());
        MvcResult bootstrap = mockMvc.perform(get("/auth/csrf"))
                .andExpect(status().isOk())
                .andReturn();
        String token = JsonPath.read(bootstrap.getResponse().getContentAsString(), "$.token");
        Cookie cookie = bootstrap.getResponse().getCookie("XSRF-TOKEN");

        mockMvc.perform(post("/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .cookie(cookie)
                        .header("X-XSRF-TOKEN", token)
                        .content(LOGIN_BODY))
                .andExpect(status().isOk());
    }

    @Test
    @DisplayName("an authenticated logout without CSRF is refused before the service runs")
    void authenticatedLogoutWithoutCsrfIsForbidden() throws Exception {
        when(accessTokenIssuer.verify(eq(TOKEN), any())).thenReturn(Optional.of(
                new JwtAccessTokenIssuer.TokenClaims(USER_ID, RoleName.PATIENT,
                        NOW.plusSeconds(900))));

        mockMvc.perform(post("/auth/logout").header("Authorization", "Bearer " + TOKEN))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("AUTH-011"));

        verify(authService, never()).logout(any(), any(), any());
    }

    @Test
    @DisplayName("an anonymous protected request is 401, not 403")
    void anonymousRequestIsUnauthorized() throws Exception {
        mockMvc.perform(post("/auth/logout").with(csrfToken()))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("AUTH-002"));
    }

    @Test
    @DisplayName("a second bootstrap with the issued cookie keeps the token instead of rotating it")
    void repeatedBootstrapKeepsTheIssuedToken() throws Exception {
        MvcResult first = mockMvc.perform(get("/auth/csrf"))
                .andExpect(status().isOk())
                .andReturn();
        String token = JsonPath.read(first.getResponse().getContentAsString(), "$.token");
        Cookie cookie = first.getResponse().getCookie("XSRF-TOKEN");

        MvcResult second = mockMvc.perform(get("/auth/csrf").cookie(cookie))
                .andExpect(status().isOk())
                .andReturn();
        String repeated = JsonPath.read(second.getResponse().getContentAsString(), "$.token");

        org.assertj.core.api.Assertions.assertThat(repeated).isEqualTo(token);
        org.assertj.core.api.Assertions.assertThat(second.getResponse().getCookie("XSRF-TOKEN"))
                .isNull();
    }

    @Test
    @DisplayName("a request whose CSRF cookie was lost is refused and issued the cookie that then works")
    void rejectionWithoutCookieIssuesTheRecoverableCookie() throws Exception {
        when(authService.login(any())).thenReturn(tokens());

        // Exactly the reported state: the page still holds a token, the browser no longer has the
        // cookie, so the two values differ. The rejection must hand out the cookie that repairs it.
        MvcResult rejected = mockMvc.perform(post("/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .header("X-XSRF-TOKEN", CSRF_TOKEN)
                        .content(LOGIN_BODY))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("AUTH-011"))
                .andReturn();

        Cookie issued = rejected.getResponse().getCookie("XSRF-TOKEN");
        org.assertj.core.api.Assertions.assertThat(issued).isNotNull();
        org.assertj.core.api.Assertions.assertThat(issued.getValue()).isNotEqualTo(CSRF_TOKEN);

        mockMvc.perform(post("/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .cookie(issued)
                        .header("X-XSRF-TOKEN", issued.getValue())
                        .content(LOGIN_BODY))
                .andExpect(status().isOk());
    }
}
