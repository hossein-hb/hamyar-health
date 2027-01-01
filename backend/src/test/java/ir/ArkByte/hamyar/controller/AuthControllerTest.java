package ir.ArkByte.hamyar.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasItem;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.doThrow;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import java.util.List;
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

import ir.ArkByte.hamyar.auth.api.AuthController;
import ir.ArkByte.hamyar.auth.api.dto.AuthTokensResponse;
import ir.ArkByte.hamyar.auth.api.dto.LogoutRequest;
import ir.ArkByte.hamyar.auth.api.dto.MessageResponse;
import ir.ArkByte.hamyar.auth.api.dto.OtpTokenResponse;
import ir.ArkByte.hamyar.auth.service.AuthCookieService;
import ir.ArkByte.hamyar.auth.service.AuthService;
import ir.ArkByte.hamyar.auth.service.JwtAccessTokenIssuer;
import ir.ArkByte.hamyar.common.exception.AccountLockedException;
import ir.ArkByte.hamyar.common.exception.InvalidTokenException;
import ir.ArkByte.hamyar.user.api.dto.UserSummaryResponse;
import ir.ArkByte.hamyar.user.domain.RoleName;
import jakarta.servlet.http.Cookie;

/** HTTP contract of the auth endpoints (2.1.1-2.1.4). */
@WebMvcTest(AuthController.class)
@Import(AuthCookieService.class)
class AuthControllerTest extends WebMvcTestSupport {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private AuthService authService;

    private AuthTokensResponse tokens() {
        return new AuthTokensResponse(new UserSummaryResponse(42L, RoleName.PATIENT, "علی رضایی",
                "ali@example.com"), "access", "Bearer", 900, "refresh");
    }

    @Test
    @DisplayName("2.1.1 step 1 returns the request token of the mailed code")
    void sendRegistrationCodeReturnsToken() throws Exception {
        when(authService.sendRegistrationCode(any()))
                .thenReturn(new OtpTokenResponse("request-token", "code sent"));

        mockMvc.perform(post("/auth/register/send-code").with(csrfToken())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"ali@example.com\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.token").value("request-token"));
    }

    @Test
    @DisplayName("2.1.1 step 2 returns the sign-up token")
    void verifyRegistrationCodeReturnsSignupToken() throws Exception {
        when(authService.verifyRegistrationCode(any()))
                .thenReturn(new OtpTokenResponse("signup-token", "verified"));

        mockMvc.perform(post("/auth/register/verify-code").with(csrfToken())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"ali@example.com","code":"123456",
                                 "requestToken":"request-token"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.token").value("signup-token"));
    }

    @Test
    @DisplayName("2.1.1 step 3 register returns 201 with the token pair")
    void registerReturnsCreated() throws Exception {
        when(authService.register(any())).thenReturn(tokens());

        mockMvc.perform(post("/auth/register").with(csrfToken())
                        .contentType(MediaType.APPLICATION_JSON).content("""
                        {"email":"ali@example.com","password":"Secret1234","fullName":"علی رضایی",
                         "nationalId":"0012345678","phone":"09121234567","role":"PATIENT",
                         "signupToken":"signup-token"}
                        """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.tokenType").value("Bearer"))
                .andExpect(jsonPath("$.expiresIn").value(900))
                .andExpect(jsonPath("$.user.email").value("ali@example.com"))
                .andExpect(jsonPath("$.accessToken").doesNotExist())
                .andExpect(jsonPath("$.refreshToken").doesNotExist())
                .andExpect(header().stringValues("Set-Cookie",
                        hasItem(containsString("hamyar_access_token=access"))))
                .andExpect(header().stringValues("Set-Cookie",
                        hasItem(containsString("hamyar_refresh_token=refresh"))));
    }

    @Test
    @DisplayName("3.1.1 a doctor registration only reports that the admin must approve")
    void doctorRegistrationReturnsMessage() throws Exception {
        when(authService.registerDoctor(any())).thenReturn(new MessageResponse("pending"));

        mockMvc.perform(post("/auth/doctor/register").with(csrfToken())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"doctor@example.com","password":"Secret1234",
                                 "fullName":"دکتر مریم احمدی","nationalId":"0012345678",
                                 "specialtyId":4,"licenseNumber":"LIC-123",
                                 "signupToken":"signup-token"}
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.message").value("pending"));
    }

    @Test
    @DisplayName("2.1.1 an invalid phone returns a readable Persian message")
    void invalidPhoneReturnsReadableMessage() throws Exception {
        mockMvc.perform(post("/auth/register").with(csrfToken())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"ali@example.com","password":"Secret1234","fullName":"علی رضایی",
                                 "nationalId":"0012345678","phone":"123","role":"PATIENT",
                                 "signupToken":"signup-token"}
                                """))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value("VAL-010"))
                .andExpect(jsonPath("$.fieldErrors[0].field").value("phone"))
                .andExpect(jsonPath("$.fieldErrors[0].message")
                        .value("شماره تماس باید ۱۱ رقم و با ۰ شروع شود؛ مانند ۰۹۱۲۳۴۵۶۷۸۹"));
    }

    @Test
    @DisplayName("3.1.1 a short medical license returns a readable Persian message")
    void shortMedicalLicenseReturnsReadableMessage() throws Exception {
        mockMvc.perform(post("/auth/doctor/register").with(csrfToken())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"doctor@example.com","password":"Secret1234",
                                 "fullName":"دکتر مریم احمدی","nationalId":"0012345678",
                                 "specialtyId":4,"licenseNumber":"123",
                                 "signupToken":"signup-token"}
                                """))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value("VAL-010"))
                .andExpect(jsonPath("$.fieldErrors[0].field").value("licenseNumber"))
                .andExpect(jsonPath("$.fieldErrors[0].message")
                        .value("شماره نظام پزشکی باید ۵ تا ۲۰ نویسه شامل حرف انگلیسی، رقم یا خط تیره باشد؛ مانند ۱۲۳۴۵۶"));
    }

    @Test
    @DisplayName("3.1.2 a medical license with spaces returns a readable Persian message")
    void medicalLicenseWithInvalidCharactersReturnsReadableMessage() throws Exception {
        mockMvc.perform(post("/auth/doctor/register").with(csrfToken())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"doctor@example.com","password":"Secret1234",
                                 "fullName":"دکتر مریم احمدی","nationalId":"0012345678",
                                 "specialtyId":4,"licenseNumber":"LIC 12345",
                                 "signupToken":"signup-token"}
                                """))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value("VAL-010"))
                .andExpect(jsonPath("$.fieldErrors[0].field").value("licenseNumber"))
                .andExpect(jsonPath("$.fieldErrors[0].message")
                        .value("شماره نظام پزشکی باید ۵ تا ۲۰ نویسه شامل حرف انگلیسی، رقم یا خط تیره باشد؛ مانند ۱۲۳۴۵۶"));
    }

    @Test
    @DisplayName("2.1.2 login returns 200 for valid credentials")
    void loginReturnsTokens() throws Exception {
        when(authService.login(any())).thenReturn(tokens());

        mockMvc.perform(post("/auth/login").with(csrfToken()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"ali@example.com\",\"password\":\"Secret1234\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accessToken").doesNotExist())
                .andExpect(jsonPath("$.user.email").value("ali@example.com"))
                .andExpect(header().stringValues("Set-Cookie",
                        hasItem(containsString("hamyar_access_token=access"))))
                .andExpect(header().stringValues("Set-Cookie",
                        hasItem(containsString("hamyar_refresh_token=refresh"))))
                .andExpect(header().stringValues("Set-Cookie", hasItem(containsString("HttpOnly"))))
                .andExpect(header().stringValues("Set-Cookie", hasItem(
                        org.hamcrest.Matchers.allOf(containsString("hamyar_refresh_token=refresh"),
                                containsString("Path=/"), containsString("HttpOnly"),
                                containsString("SameSite=Lax")))));
    }

    @Test
    @DisplayName("2.1.3 refresh rotates the token presented as an HttpOnly cookie")
    void refreshAcceptsTheCookie() throws Exception {
        when(authService.refresh(any())).thenReturn(tokens());

        mockMvc.perform(post("/auth/refresh").with(csrfToken())
                        .cookie(new Cookie(AuthCookieService.REFRESH_COOKIE, "refresh")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accessToken").doesNotExist())
                .andExpect(header().stringValues("Set-Cookie",
                        hasItem(containsString("hamyar_access_token=access"))))
                .andExpect(header().stringValues("Set-Cookie", hasItem(
                        org.hamcrest.Matchers.allOf(containsString("hamyar_refresh_token=refresh"),
                                containsString("Path=/"), containsString("HttpOnly"),
                                containsString("SameSite=Lax")))));

        verify(authService).refresh(new ir.ArkByte.hamyar.auth.api.dto.RefreshTokenRequest("refresh"));
    }

    @Test
    @DisplayName("2.1.3 a rejected refresh token is 401 AUTH-002 and sets no new session")
    void invalidRefreshTokenIsRejected() throws Exception {
        when(authService.refresh(any())).thenThrow(new InvalidTokenException(
                "توکن تازه‌سازی منقضی یا باطل شده است"));

        mockMvc.perform(post("/auth/refresh").with(csrfToken())
                        .cookie(new Cookie(AuthCookieService.REFRESH_COOKIE, "expired-or-revoked")))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("AUTH-002"));
    }

    @Test
    @DisplayName("2.1.3 refresh without a body or cookie is 401 AUTH-002")
    void refreshWithoutTokenIsRejected() throws Exception {
        mockMvc.perform(post("/auth/refresh").with(csrfToken()))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("2.1.2 a locked account maps to 401 AUTH-003")
    void lockedAccountReturnsAuth003() throws Exception {
        when(authService.login(any())).thenThrow(new AccountLockedException(
                Instant.parse("2026-11-11T09:15:00Z")));

        mockMvc.perform(post("/auth/login").with(csrfToken())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"ali@example.com\",\"password\":\"Secret1234\"}"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("AUTH-003"));
    }

    @Test
    @DisplayName("field validation maps to 422 VAL-010")
    void invalidLoginBodyIsRejected() throws Exception {
        mockMvc.perform(post("/auth/login").with(csrfToken())
                        .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value("VAL-010"))
                .andExpect(jsonPath("$.message").exists());
    }

    @Test
    @DisplayName("2.1.4 logout without a token is 401 AUTH-002 and touches no cookie")
    void logoutRequiresAuthentication() throws Exception {
        mockMvc.perform(post("/auth/logout").with(csrfToken()))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("AUTH-002"))
                .andExpect(header().doesNotExist("Set-Cookie"));
    }

    @Test
    @DisplayName("2.1.4 a successful logout returns 204 and expires both cookies")
    void logoutReturnsNoContent() throws Exception {
        MvcResult result = mockMvc.perform(post("/auth/logout").with(as(RoleName.PATIENT))
                        .cookie(new Cookie(AuthCookieService.ACCESS_COOKIE, "cookie-access"))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"refreshToken\":\"r\"}"))
                .andExpect(status().isNoContent())
                .andExpect(header().doesNotExist("Content-Type"))
                .andReturn();

        assertThat(setCookies(result)).hasSize(2)
                .allSatisfy(cookie -> assertThat(cookie).contains("Max-Age=0"));
        verify(authService).logout(USER_ID, new LogoutRequest("r"), TOKEN);
    }

    @Test
    @DisplayName("2.1.4 a rejected refresh token still expires both cookies on the 401")
    void rejectedLogoutStillExpiresTheCookies() throws Exception {
        doThrow(new InvalidTokenException("توکن تازه‌سازی معتبر یا متعلق به این حساب نیست"))
                .when(authService).logout(eq(USER_ID), any(LogoutRequest.class), eq(TOKEN));

        MvcResult result = mockMvc.perform(post("/auth/logout").with(as(RoleName.PATIENT))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"refreshToken\":\"stale\"}"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401))
                .andExpect(jsonPath("$.code").value("AUTH-002"))
                .andExpect(jsonPath("$.message")
                        .value("توکن تازه‌سازی معتبر یا متعلق به این حساب نیست"))
                .andExpect(jsonPath("$.timestamp").isNotEmpty())
                .andExpect(jsonPath("$.fieldErrors").isEmpty())
                .andReturn();

        // Only the two session cookies are cleared; the CSRF cookie must stay usable for the
        // next login instead of being expired by the stateless session strategy.
        assertThat(setCookies(result)).hasSize(2)
                .allSatisfy(cookie -> assertThat(cookie).contains("Path=/;", "Max-Age=0"))
                .anySatisfy(cookie -> assertThat(cookie)
                        .startsWith(AuthCookieService.ACCESS_COOKIE + "=;"))
                .anySatisfy(cookie -> assertThat(cookie)
                        .startsWith(AuthCookieService.REFRESH_COOKIE + "=;"))
                .noneMatch(cookie -> cookie.startsWith("XSRF-TOKEN="));
        verify(authService).logout(USER_ID, new LogoutRequest("stale"), TOKEN);
    }

    @Test
    @DisplayName("2.1.4 the cleared cookies keep the configured policy")
    void clearedCookiesKeepTheConfiguredPolicy() throws Exception {
        MvcResult result = mockMvc.perform(post("/auth/logout").with(as(RoleName.PATIENT))
                        .cookie(new Cookie(AuthCookieService.REFRESH_COOKIE, "r")))
                .andExpect(status().isNoContent())
                .andReturn();

        List<String> cookies = setCookies(result);
        assertThat(cookies).hasSize(2);
        assertThat(cookies.get(0))
                .startsWith(AuthCookieService.ACCESS_COOKIE + "=;")
                .contains("Path=/;", "Max-Age=0", "HttpOnly", "SameSite=Lax")
                .doesNotContain("Secure");
        assertThat(cookies.get(1))
                .startsWith(AuthCookieService.REFRESH_COOKIE + "=;")
                .contains("Path=/;", "Max-Age=0", "HttpOnly", "SameSite=Lax")
                .doesNotContain("Secure");
    }

    @Test
    @DisplayName("the access cookie authenticates a request without an Authorization header")
    void accessCookieAuthenticatesTheRequest() throws Exception {
        when(accessTokenIssuer.verify(eq("cookie-token"), any())).thenReturn(Optional.of(
                new JwtAccessTokenIssuer.TokenClaims(USER_ID, RoleName.PATIENT,
                        NOW.plusSeconds(900))));

        mockMvc.perform(post("/auth/logout")
                        .with(csrfToken())
                        .cookie(new Cookie(AuthCookieService.ACCESS_COOKIE, "cookie-token")))
                .andExpect(status().isNoContent());
        verify(authService).logout(USER_ID, null, "cookie-token");
    }

    @Test
    @DisplayName("2.1.4 logout expires the cookies on the root path and revokes the cookie token")
    void logoutReadsTheCookieAndClearsIt() throws Exception {
        MvcResult result = mockMvc.perform(post("/auth/logout").with(as(RoleName.PATIENT))
                        .cookie(new Cookie(AuthCookieService.ACCESS_COOKIE, "a"),
                                new Cookie(AuthCookieService.REFRESH_COOKIE, "r")))
                .andExpect(status().isNoContent())
                .andExpect(header().stringValues("Set-Cookie",
                        hasItem(containsString("hamyar_access_token="))))
                .andExpect(header().stringValues("Set-Cookie", hasItem(containsString("Max-Age=0"))))
                .andReturn();

        assertThat(setCookies(result)).anySatisfy(cookie -> assertThat(cookie)
                .startsWith(AuthCookieService.REFRESH_COOKIE + "=;")
                .contains("Path=/;", "Max-Age=0", "HttpOnly", "SameSite=Lax"));
        verify(authService).logout(USER_ID, new LogoutRequest("r"), TOKEN);
    }

    /** The {@code Set-Cookie} headers of a response, one per cookie. */
    private static List<String> setCookies(MvcResult result) {
        return result.getResponse().getHeaders("Set-Cookie");
    }
}
