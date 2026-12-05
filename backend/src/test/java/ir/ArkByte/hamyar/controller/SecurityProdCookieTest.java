package ir.ArkByte.hamyar.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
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
}