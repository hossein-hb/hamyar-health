package ir.ArkByte.hamyar.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;

import java.time.Clock;
import java.time.Instant;
import java.util.Arrays;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.mock.web.MockHttpServletRequest;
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
    protected static final String CSRF_TOKEN = "test-csrf-token";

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
            addCsrfToken(request);
            return request;
        };
    }

    protected RequestPostProcessor csrfToken() {
        return request -> {
            addCsrfToken(request);
            return request;
        };
    }

    private static void addCsrfToken(MockHttpServletRequest request) {
        request.addHeader("X-XSRF-TOKEN", CSRF_TOKEN);
        Cookie[] current = request.getCookies();
        Cookie[] cookies = current == null ? new Cookie[1]
                : Arrays.copyOf(current, current.length + 1);
        cookies[cookies.length - 1] = new Cookie("XSRF-TOKEN", CSRF_TOKEN);
        request.setCookies(cookies);
    }
}
