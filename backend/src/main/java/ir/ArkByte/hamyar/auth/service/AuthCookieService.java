package ir.ArkByte.hamyar.auth.service;

import java.time.Duration;
import java.util.Optional;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseCookie;
import org.springframework.stereotype.Component;

import ir.ArkByte.hamyar.auth.api.dto.AuthTokensResponse;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/**
 * Sends the issued token pair to the browser as HttpOnly cookies.
 *
 * <p>The tokens are never written into a response body, so page scripts cannot read them and a
 * cross-site scripting flaw cannot lift an access or refresh token out of the page. Both cookies
 * belong to this back end, {@code SameSite} (Lax by default) keeps a cross-site form post from
 * carrying them, and the refresh cookie is scoped to {@code /auth}, where it is rotated or
 * revoked.</p>
 */
@Component
public class AuthCookieService {

    /** Access-token cookie; sent with every API call. */
    public static final String ACCESS_COOKIE = "hamyar_access_token";
    /** Refresh-token cookie; sent only to the auth endpoints. */
    public static final String REFRESH_COOKIE = "hamyar_refresh_token";

    private static final String ACCESS_COOKIE_PATH = "/";
    /** The refresh token is only needed by /auth/refresh and /auth/logout. */
    private static final String REFRESH_COOKIE_PATH = "/auth";

    private final boolean secure;
    private final String sameSite;

    public AuthCookieService(@Value("${hamyar.auth.cookie-secure:false}") boolean secure,
                             @Value("${hamyar.auth.cookie-same-site:Lax}") String sameSite) {
        this.secure = secure;
        this.sameSite = sameSite;
    }

    /** Writes both cookies of a fresh token pair; each one expires with its token. */
    public void writeTokens(HttpServletResponse response, AuthTokensResponse tokens) {
        setCookie(response, ACCESS_COOKIE, tokens.accessToken(), ACCESS_COOKIE_PATH,
                tokens.expiresIn());
        setCookie(response, REFRESH_COOKIE, tokens.refreshToken(), REFRESH_COOKIE_PATH,
                (int) AuthService.REFRESH_TOKEN_TTL.toSeconds());
    }

    /** Expires both cookies, which is the browser side of a logout. */
    public void clearTokens(HttpServletResponse response) {
        setCookie(response, ACCESS_COOKIE, "", ACCESS_COOKIE_PATH, 0);
        setCookie(response, REFRESH_COOKIE, "", REFRESH_COOKIE_PATH, 0);
    }

    /** The access token presented as a cookie, if any. */
    public static Optional<String> readAccessToken(HttpServletRequest request) {
        return readCookie(request, ACCESS_COOKIE);
    }

    /** The refresh token presented as a cookie, if any. */
    public static Optional<String> readRefreshToken(HttpServletRequest request) {
        return readCookie(request, REFRESH_COOKIE);
    }

    /** Value of one non-blank cookie. */
    public static Optional<String> readCookie(HttpServletRequest request, String name) {
        Cookie[] cookies = request.getCookies();
        if (cookies == null) {
            return Optional.empty();
        }
        for (Cookie cookie : cookies) {
            if (name.equals(cookie.getName()) && cookie.getValue() != null
                    && !cookie.getValue().isBlank()) {
                return Optional.of(cookie.getValue());
            }
        }
        return Optional.empty();
    }

    private void setCookie(HttpServletResponse response, String name, String value, String path,
                           int maxAgeSeconds) {
        ResponseCookie cookie = ResponseCookie.from(name, value == null ? "" : value)
                .httpOnly(true)
                .secure(secure)
                .path(path)
                .maxAge(Duration.ofSeconds(maxAgeSeconds))
                .sameSite(sameSite)
                .build();
        response.addHeader(HttpHeaders.SET_COOKIE, cookie.toString());
    }
}
