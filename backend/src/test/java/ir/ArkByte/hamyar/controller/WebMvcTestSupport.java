package ir.ArkByte.hamyar.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;

import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import ir.ArkByte.hamyar.auth.service.AccessTokenStore;
import ir.ArkByte.hamyar.auth.service.JwtAccessTokenIssuer;
import ir.ArkByte.hamyar.common.security.ActiveUserDirectory;
import ir.ArkByte.hamyar.common.security.SecurityConfig;
import ir.ArkByte.hamyar.user.domain.RoleName;
import jakarta.servlet.http.Cookie;

/**
 * Shared setup of the controller slices: the real security chain, with only the token codec and the
 * clock replaced.
 *
 * <p>Requests authenticate exactly like production: {@link #as(RoleName)} stubs a verified token and
 * adds the {@code Authorization} header, so the real filter, the real entry point and the real
 * method-security rules are exercised.</p>
 */
@Import(SecurityConfig.class)
abstract class WebMvcTestSupport {

    protected static final long USER_ID = 1L;
    protected static final Instant NOW = Instant.parse("2026-11-11T09:00:00Z");
    protected static final String TOKEN = "test-token";

    @MockitoBean
    protected JwtAccessTokenIssuer accessTokenIssuer;

    @MockitoBean
    protected Clock clock;

    /** The filter also requires the token to be live in Redis; every test token is. */
    @MockitoBean
    protected AccessTokenStore accessTokenStore;

    /** The filter asks whether the account is still enabled; every test token belongs to an active one. */
    @MockitoBean
    protected ActiveUserDirectory activeUserDirectory;

    @BeforeEach
    void baseSetup() {
        lenient().when(clock.instant()).thenReturn(NOW);
        lenient().when(activeUserDirectory.isActive(any())).thenReturn(true);
        lenient().when(accessTokenStore.isActive(anyString())).thenReturn(true);
    }

    /** A valid access token for a caller holding {@code role}. */
    protected RequestPostProcessor as(RoleName role) {
        lenient().when(accessTokenIssuer.verify(eq(TOKEN), any()))
                .thenReturn(Optional.of(new JwtAccessTokenIssuer.TokenClaims(USER_ID, role,
                        NOW.plusSeconds(900))));
        return request -> {
            request.addHeader("Authorization", "Bearer " + TOKEN);
            return request;
        };
    }

    /**
     * Mirrors the /auth/csrf contract with CookieCsrfTokenRepository: send the token in the
     * XSRF-TOKEN cookie and echo it in the X-XSRF-TOKEN header.
     */
    protected RequestPostProcessor csrfToken() {
        String token = UUID.randomUUID().toString();
        return request -> {
            List<Cookie> cookies = new ArrayList<>();
            Cookie[] existingCookies = request.getCookies();
            if (existingCookies != null) {
                for (Cookie cookie : existingCookies) {
                    if (!"XSRF-TOKEN".equals(cookie.getName())) {
                        cookies.add(cookie);
                    }
                }
            }

            Cookie csrfCookie = new Cookie("XSRF-TOKEN", token);
            csrfCookie.setPath("/");
            cookies.add(csrfCookie);
            request.setCookies(cookies.toArray(Cookie[]::new));
            request.addHeader("X-XSRF-TOKEN", token);
            return request;
        };
    }
}
