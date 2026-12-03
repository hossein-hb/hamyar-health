package ir.ArkByte.hamyar.auth.service;

import java.time.Duration;
import java.time.Instant;
import java.util.Date;
import java.util.Optional;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import ir.ArkByte.hamyar.user.domain.RoleName;
import ir.ArkByte.hamyar.user.domain.User;

/**
 * Issues and verifies the stateless access token of API v2 (phase 5) with JJWT.
 *
 * <p>The token is an HS256 JWS over the minimal claim set {@code iss}, {@code aud}, {@code sub},
 * {@code role}, {@code iat} and {@code exp}. No personal data beyond the user id and the role is
 * embedded (ERD D15). Signing, signature comparison, expiry and audience checks are JJWT's; the
 * parser only accepts tokens of this issuer and of the access audience, so a refresh token can
 * never be presented as an access token.</p>
 *
 * <p>A valid signature is not the whole story: {@link AccessTokenStore} keeps every issued token in
 * Redis for its whole lifetime, so the filter can revoke a session before the token expires.</p>
 */
@Component
public class JwtAccessTokenIssuer {

    /** Tolerated clock skew for a token that claims to be issued in the future. */
    private static final long CLOCK_SKEW_SECONDS = 60;

    private final JwtTokenSupport tokens;
    private final Duration ttl;

    public JwtAccessTokenIssuer(JwtTokenSupport tokens,
                                @Value("${hamyar.auth.access-token-ttl:15m}") Duration ttl) {
        if (ttl == null || ttl.isNegative() || ttl.isZero()) {
            throw new IllegalStateException("hamyar.auth.access-token-ttl must be positive");
        }
        this.tokens = tokens;
        this.ttl = ttl;
    }

    /** How long an issued access token lives; also the Redis entry's lifetime. */
    public Duration ttl() {
        return ttl;
    }

    /** The same lifetime in whole seconds, as {@code expiresIn} of the auth responses. */
    public int ttlSeconds() {
        return (int) ttl.toSeconds();
    }

    /**
     * Issues one access token for the user.
     *
     * @param user the authenticated account with its role fetched
     * @param now  the issue instant, taken from the injected clock
     * @return the signed JWT
     */
    public String issue(User user, Instant now) {
        return tokens.builder()
                .audience().add(JwtTokenSupport.ACCESS_AUDIENCE).and()
                .subject(String.valueOf(user.getId()))
                .claim("role", user.getRole().getName().name())
                .issuedAt(Date.from(now))
                .expiration(Date.from(now.plus(ttl)))
                .signWith(tokens.key(), Jwts.SIG.HS256)
                .compact();
    }

    /**
     * Verifies one access token and returns its claims.
     *
     * <p>Returns empty for any malformed, forged, expired, mis-audienced or foreign token; the
     * caller turns that into {@code 401 AUTH-002} without leaking which check failed.</p>
     *
     * @param token the compact serialization received in the {@code Authorization} header
     * @param now   the current instant, taken from the injected clock
     */
    public Optional<TokenClaims> verify(String token, Instant now) {
        if (token == null || token.isBlank()) {
            return Optional.empty();
        }
        try {
            Claims claims = tokens.parser(JwtTokenSupport.ACCESS_AUDIENCE, now)
                    .parseSignedClaims(token)
                    .getPayload();
            if (claims.getExpiration() == null) {
                return Optional.empty();
            }
            Date issuedAt = claims.getIssuedAt();
            if (issuedAt == null
                    || issuedAt.toInstant().isAfter(now.plusSeconds(CLOCK_SKEW_SECONDS))) {
                return Optional.empty();
            }
            long userId = Long.parseLong(claims.getSubject());
            RoleName role = RoleName.valueOf(claims.get("role", String.class));
            return Optional.of(new TokenClaims(userId, role,
                    claims.getExpiration().toInstant()));
        } catch (RuntimeException exception) {
            // Malformed base64 or JSON, a bad signature, an expired token, a numeric subject or a
            // role that is not in the enum.
            return Optional.empty();
        }
    }

    /**
     * Claims of a verified access token.
     *
     * <p>A class rather than a record because {@code DtoRulesTest} applies its Request/Response/
     * Params naming rule to every record of the project.</p>
     */
    public static final class TokenClaims {

        private final Long userId;
        private final RoleName role;
        private final Instant expiresAt;

        public TokenClaims(Long userId, RoleName role, Instant expiresAt) {
            this.userId = userId;
            this.role = role;
            this.expiresAt = expiresAt;
        }

        public Long userId() {
            return userId;
        }

        public RoleName role() {
            return role;
        }

        public Instant expiresAt() {
            return expiresAt;
        }
    }
}
