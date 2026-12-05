package ir.ArkByte.hamyar.common.security;

import java.io.IOException;
import java.time.Clock;
import java.util.List;
import java.util.Optional;

import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

import ir.ArkByte.hamyar.auth.service.AccessTokenStore;
import ir.ArkByte.hamyar.auth.service.AuthCookieService;
import ir.ArkByte.hamyar.auth.service.JwtAccessTokenIssuer;
import ir.ArkByte.hamyar.common.web.HamyarPrincipal;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/**
 * Stateless authentication filter: turns the {@code Authorization: Bearer <jwt>} header, or the
 * HttpOnly access-token cookie the auth endpoints set, into an {@link HamyarPrincipal} with a
 * single {@code ROLE_*} authority.
 *
 * <p>An absent or invalid token is not an error here; the request continues unauthenticated and
 * the entry point answers {@code 401 AUTH-002}, which keeps public endpoints accessible.</p>
 *
 * <p>A valid signature is not enough. Since the access tokens are also registered in Redis, the
 * token must still be live there, so a revoked session stops working before its 15 minutes are
 * over. The account must also still be enabled, checked through {@link ActiveUserDirectory} with a
 * short cache so a disabled account stops working.</p>
 */
public class JwtAuthenticationFilter extends OncePerRequestFilter {

    private static final String HEADER = "Authorization";
    private static final String PREFIX = "Bearer ";

    private final JwtAccessTokenIssuer accessTokenIssuer;
    private final AccessTokenStore accessTokenStore;
    private final ActiveUserDirectory activeUserDirectory;
    private final Clock clock;

    public JwtAuthenticationFilter(JwtAccessTokenIssuer accessTokenIssuer,
                                   AccessTokenStore accessTokenStore,
                                   ActiveUserDirectory activeUserDirectory, Clock clock) {
        this.accessTokenIssuer = accessTokenIssuer;
        this.accessTokenStore = accessTokenStore;
        this.activeUserDirectory = activeUserDirectory;
        this.clock = clock;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
                                    FilterChain chain) throws ServletException, IOException {
        Optional<String> token = presentedToken(request);
        if (token.isPresent() && SecurityContextHolder.getContext().getAuthentication() == null) {
            accessTokenIssuer.verify(token.get(), clock.instant())
                    .filter(claims -> accessTokenStore.isActive(token.get()))
                    .filter(claims -> activeUserDirectory.isActive(claims.userId()))
                    .ifPresent(claims -> {
                        HamyarPrincipal principal = new HamyarPrincipal(claims.userId(), claims.role());
                        UsernamePasswordAuthenticationToken authentication =
                                new UsernamePasswordAuthenticationToken(principal, null,
                                        List.of(new SimpleGrantedAuthority(
                                                "ROLE_" + claims.role().name())));
                        SecurityContextHolder.getContext().setAuthentication(authentication);
                    });
        }
        chain.doFilter(request, response);
    }

    /** The bearer header wins; a browser session presents the same token as a cookie. */
    private static Optional<String> presentedToken(HttpServletRequest request) {
        Optional<String> header = bearerToken(request);
        return header.isPresent() ? header : AuthCookieService.readAccessToken(request);
    }

    private static Optional<String> bearerToken(HttpServletRequest request) {
        String header = request.getHeader(HEADER);
        if (header == null || !header.startsWith(PREFIX)) {
            return Optional.empty();
        }
        String token = header.substring(PREFIX.length()).trim();
        return token.isEmpty() ? Optional.empty() : Optional.of(token);
    }
}
