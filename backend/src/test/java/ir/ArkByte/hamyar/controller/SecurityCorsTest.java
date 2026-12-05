package ir.ArkByte.hamyar.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import ir.ArkByte.hamyar.auth.api.AuthController;
import ir.ArkByte.hamyar.auth.api.dto.OtpTokenResponse;
import ir.ArkByte.hamyar.auth.service.AuthCookieService;
import ir.ArkByte.hamyar.auth.service.AuthService;
import com.jayway.jsonpath.JsonPath;
import jakarta.servlet.http.Cookie;

/**
 * CORS contract of the API: only the origins named by {@code hamyar.cors.allowed-origin} (plus the
 * loopback dev pair) may call it cross-origin with credentials.
 */
@WebMvcTest(AuthController.class)
@Import(AuthCookieService.class)
class SecurityCorsTest extends WebMvcTestSupport {

    private static final String SEND_CODE = "/auth/register/send-code";
    private static final String LOCALHOST_ORIGIN = "http://localhost:5173";
    private static final String LOOPBACK_IP_ORIGIN = "http://127.0.0.1:5173";
    private static final String FOREIGN_ORIGIN = "https://evil.example.com";

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private AuthService authService;

    @Test
    @DisplayName("a preflight from the localhost front-end is allowed with credentials")
    void preflightFromLocalhostIsAllowed() throws Exception {
        mockMvc.perform(preflight(LOCALHOST_ORIGIN))
                .andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN, LOCALHOST_ORIGIN))
                .andExpect(header().string(HttpHeaders.ACCESS_CONTROL_ALLOW_CREDENTIALS, "true"))
                .andExpect(header().string(HttpHeaders.ACCESS_CONTROL_ALLOW_HEADERS,
                    org.hamcrest.Matchers.containsStringIgnoringCase("X-XSRF-TOKEN")));
    }

    @Test
    @DisplayName("a preflight from the 127.0.0.1 front-end is allowed with credentials")
    void preflightFromLoopbackIpIsAllowed() throws Exception {
        mockMvc.perform(preflight(LOOPBACK_IP_ORIGIN))
                .andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN, LOOPBACK_IP_ORIGIN))
                .andExpect(header().string(HttpHeaders.ACCESS_CONTROL_ALLOW_CREDENTIALS, "true"));
    }

    @Test
    @DisplayName("a preflight from a foreign origin is rejected")
    void preflightFromForeignOriginIsRejected() throws Exception {
        mockMvc.perform(preflight(FOREIGN_ORIGIN))
                .andExpect(status().isForbidden())
                .andExpect(header().doesNotExist(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN));
    }

    @Test
    @DisplayName("send-code stays public without an access token")
    void sendCodeNeedsNoAccessToken() throws Exception {
        when(authService.sendRegistrationCode(any()))
                .thenReturn(new OtpTokenResponse("request-token", "code sent"));

        mockMvc.perform(post(SEND_CODE).with(csrfToken()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"ali@example.com\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.token").value("request-token"));
    }

        @Test
        @DisplayName("a public state-changing request succeeds with the issued CSRF cookie and header")
        void validCsrfTokenAllowsPublicAuthMutation() throws Exception {
        when(authService.sendRegistrationCode(any()))
            .thenReturn(new OtpTokenResponse("request-token", "code sent"));
        MvcResult tokenResponse = mockMvc.perform(get("/auth/csrf"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.token").isNotEmpty())
            .andReturn();
        String token = JsonPath.read(tokenResponse.getResponse().getContentAsString(), "$.token");
        Cookie cookie = tokenResponse.getResponse().getCookie("XSRF-TOKEN");

        mockMvc.perform(post(SEND_CODE).cookie(cookie).header("X-XSRF-TOKEN", token)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"ali@example.com\"}"))
            .andExpect(status().isOk());
        }

        @Test
        @DisplayName("a public state-changing request with a missing CSRF token is rejected")
        void missingCsrfTokenBlocksPublicAuthMutation() throws Exception {
        mockMvc.perform(post(SEND_CODE).contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"ali@example.com\"}"))
            .andExpect(status().isForbidden());

        verify(authService, never()).sendRegistrationCode(any());
        }

    @Test
    @DisplayName("a public state-changing request with a mismatched CSRF token is rejected")
    void mismatchedCsrfTokenBlocksPublicAuthMutation() throws Exception {
        mockMvc.perform(post(SEND_CODE).cookie(new Cookie("XSRF-TOKEN", "cookie-token"))
                        .header("X-XSRF-TOKEN", "different-token")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"ali@example.com\"}"))
                .andExpect(status().isForbidden());

        verify(authService, never()).sendRegistrationCode(any());
    }

    @Test
    @DisplayName("a real request from a foreign origin is rejected")
    void requestFromForeignOriginIsRejected() throws Exception {
        mockMvc.perform(post("/auth/login").header(HttpHeaders.ORIGIN, FOREIGN_ORIGIN)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"ali@example.com\",\"password\":\"Secret1234\"}"))
                .andExpect(status().isForbidden())
                .andExpect(header().doesNotExist(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN));
    }

    /** A CORS preflight for {@code POST /auth/register/send-code} from {@code origin}. */
    private static MockHttpServletRequestBuilder preflight(String origin) {
        return options(SEND_CODE)
                .header(HttpHeaders.ORIGIN, origin)
                .header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, "POST")
                .header(HttpHeaders.ACCESS_CONTROL_REQUEST_HEADERS, "content-type,x-xsrf-token");
    }
}
