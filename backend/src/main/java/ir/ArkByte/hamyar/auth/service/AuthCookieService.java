package ir.ArkByte.hamyar.auth.service;

import java.time.Duration;
import java.util.List;
import java.util.Optional;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.ResponseCookie;
import org.springframework.stereotype.Component;

import ir.ArkByte.hamyar.auth.api.dto.AuthTokensResponse;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;

/**
 * Builds the HttpOnly cookies that carry the issued token pair to the browser.
 *
 * <p>The tokens are never written into a response body, so page scripts cannot read them and a
 * cross-site scripting flaw cannot lift an access or refresh token out of the page. Both cookies
 * belong to this back end, {@code SameSite} (Lax by default) keeps a cross-site form post from
 * carrying them, and both are scoped to {@code /} so the browser sends the refresh cookie to the
 * refresh and logout endpoints through every supported path: the Vite development proxy and the
 * production Nginx proxy expose them under {@code /api/auth}, while direct back-end calls use
 * {@code /auth}.</p>
 *
 * <p>This class only decides the cookie policy; the controller puts the returned cookies on the
 * response as {@code Set-Cookie} headers, so the HTTP layer stays out of here.</p>
 */
@Component
public class AuthCookieService {

    /** Access-token cookie; sent with every API call. */
    public static final String ACCESS_COOKIE = "hamyar_access_token";
    /** Refresh-token cookie; HttpOnly, and read only by the refresh and logout endpoints. */
    public static final String REFRESH_COOKIE = "hamyar_refresh_token";

    /**
     * Both cookies use the site root: the browser calls {@code /api/auth/refresh} through the
     * development and production proxies, while direct clients call {@code /auth/refresh}. A
     * path of {@code /auth} matches neither browser URL behind the {@code /api} prefix.
     */
    private static final String COOKIE_PATH = "/";

    private final boolean secure;
    private final String sameSite;
    private final int refreshCookieMaxAgeSeconds;

    public AuthCookieService(@Value("${hamyar.auth.cookie-secure:false}") boolean secure,
                             @Value("${hamyar.auth.cookie-same-site:Lax}") String sameSite,
                             @Value("${hamyar.auth.refresh-token-ttl:7d}") Duration refreshTtl) {
        this.secure = secure;
        this.sameSite = sameSite;
        this.refreshCookieMaxAgeSeconds = (int) refreshTtl.toSeconds();
    }

    /** Both cookies of a fresh token pair; each one expires with its token. */
    public List<ResponseCookie> issue(AuthTokensResponse tokens) {
        return List.of(
                cookie(ACCESS_COOKIE, tokens.accessToken(), COOKIE_PATH,
                        tokens.expiresIn()),
                cookie(REFRESH_COOKIE, tokens.refreshToken(), COOKIE_PATH,
                        refreshCookieMaxAgeSeconds));
    }

    /** Both cookies expired, which is the browser side of a logout. */
    public List<ResponseCookie> cleared() {
        return List.of(
                cookie(ACCESS_COOKIE, "", COOKIE_PATH, 0),
                cookie(REFRESH_COOKIE, "", COOKIE_PATH, 0));
    }

    /** The access token presented as a cookie, if any. */
    public static Optional<String> readAccessToken(HttpServletRequest request) {
        return readCookie(request, ACCESS_COOKIE);
    }

    /** The access token as presented by the bearer header, or the browser cookie as fallback. */
    public static Optional<String> readPresentedAccessToken(HttpServletRequest request) {
        String authorization = request.getHeader("Authorization");
        if (authorization != null && authorization.startsWith("Bearer ")) {
            String token = authorization.substring("Bearer ".length()).trim();
            if (!token.isEmpty()) {
                return Optional.of(token);
            }
        }
        return readAccessToken(request);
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

    /** One cookie under the configured policy. */
    private ResponseCookie cookie(String name, String value, String path, int maxAgeSeconds) {
        return ResponseCookie.from(name, value == null ? "" : value)
                .httpOnly(true)
                .secure(secure)
                .path(path)
                .maxAge(Duration.ofSeconds(maxAgeSeconds))
                .sameSite(sameSite)
                .build();
    }
}
