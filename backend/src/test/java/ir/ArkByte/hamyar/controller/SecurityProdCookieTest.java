package ir.ArkByte.hamyar.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import jakarta.servlet.http.Cookie;

import ir.ArkByte.hamyar.auth.api.AuthController;
import ir.ArkByte.hamyar.auth.service.AuthCookieService;
import ir.ArkByte.hamyar.auth.service.AuthService;
import ir.ArkByte.hamyar.user.domain.RoleName;

@WebMvcTest(AuthController.class)
@Import(AuthCookieService.class)
@TestPropertySource(properties = "hamyar.auth.cookie-secure=true")
class SecurityProdCookieTest extends WebMvcTestSupport {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private AuthService authService;

    @Test
    void csrfBootstrapCookieUsesSecureLaxAttributesAndRemainsReadable() throws Exception {
        var result = mockMvc.perform(get("/auth/csrf"))
                .andExpect(status().isOk())
                .andReturn();
        List<String> cookies = result.getResponse().getHeaders("Set-Cookie");
        String csrfCookieHeader = cookies.stream()
                .filter(cookie -> cookie.startsWith("XSRF-TOKEN="))
                .findFirst()
                .orElseThrow();
        Cookie csrfCookie = result.getResponse().getCookie("XSRF-TOKEN");

        assertThat(csrfCookieHeader).contains("Secure", "Path=/");
        assertThat(csrfCookie).isNotNull();
        assertThat(csrfCookie.getSecure()).isTrue();
        assertThat(csrfCookie.getAttribute("SameSite")).isEqualTo("Lax");
        assertThat(csrfCookie.isHttpOnly()).isFalse();
    }

    @Test
    void logoutClearsTheRefreshCookieWithSecureHttpOnlyLaxAndRootPath() throws Exception {
        var result = mockMvc.perform(post("/auth/logout").with(as(RoleName.PATIENT)))
                .andExpect(status().isNoContent())
                .andReturn();

        List<String> cookies = result.getResponse().getHeaders("Set-Cookie");
        assertThat(cookies).hasSize(2).anySatisfy(cookie -> assertThat(cookie)
                .startsWith(AuthCookieService.REFRESH_COOKIE + "=;")
                .contains("Path=/;", "Max-Age=0", "HttpOnly", "Secure", "SameSite=Lax"));
        assertThat(cookies).anySatisfy(cookie -> assertThat(cookie)
                .startsWith(AuthCookieService.ACCESS_COOKIE + "=;")
                .contains("Path=/;", "Max-Age=0", "HttpOnly", "Secure", "SameSite=Lax"));
    }
}