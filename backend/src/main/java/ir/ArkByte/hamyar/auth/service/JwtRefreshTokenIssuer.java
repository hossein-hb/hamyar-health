package ir.ArkByte.hamyar.auth.service;

import java.time.Duration;
import java.time.Instant;
import java.util.Date;
import java.util.Optional;
import java.util.UUID;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import ir.ArkByte.hamyar.user.domain.User;

/**
 * Issues and verifies the refresh token of API v2 (2.1.3) with JJWT.
 *
 * <p>The refresh token is a signed HS256 JWT with the same issuer as the access token but its own
 * audience, so neither kind can be replayed as the other. It carries {@code sub} (the account),
 * {@code jti} (a unique id per issue), {@code iat} and an {@code exp} that is far longer than the
 * access token's.</p>
 *
 * <p>Signature and expiry are JJWT's job; revocation is not. The database still stores only the
 * SHA-256 hash of the compact token ({@code refresh_tokens.token_hash}), which is what
 * {@code AuthService} looks up on refresh and logout, so rotating or revoking a token does not
 * depend on its signature being re-verified later and no raw token is ever persisted.</p>
 */
@Component
public class JwtRefreshTokenIssuer {

    private final JwtTokenSupport tokens;
    private final Duration ttl;

    public JwtRefreshTokenIssuer(JwtTokenSupport tokens,
                                 @Value("${hamyar.auth.refresh-token-ttl:7d}") Duration ttl) {
        if (ttl == null || ttl.isNegative() || ttl.isZero()) {
            throw new IllegalStateException("hamyar.auth.refresh-token-ttl must be positive");
        }
        this.tokens = tokens;
        this.ttl = ttl;
    }

    /** How long a refresh token lives; longer than the access token by configuration. */
    public Duration ttl() {
        return ttl;
    }

    /**
     * Issues one refresh token for the user.
     *
     * @param user the account the session belongs to
     * @param now  the issue instant, taken from the injected clock
     * @return the signed JWT whose SHA-256 hash is the database row
     */
    public String issue(User user, Instant now) {
        return tokens.builder()
                .audience().add(JwtTokenSupport.REFRESH_AUDIENCE).and()
                .subject(String.valueOf(user.getId()))
                .id(UUID.randomUUID().toString())
                .issuedAt(Date.from(now))
                .expiration(Date.from(now.plus(ttl)))
                .signWith(tokens.key(), Jwts.SIG.HS256)
                .compact();
    }

    /**
     * Verifies one refresh token and returns its claims.
     *
     * <p>Returns empty for any malformed, forged, expired, mis-audienced or foreign token, and for
     * a token without the {@code jti} this issuer always writes. Whether that exact token was
     * revoked or already rotated is answered by the database, not here.</p>
     */
    public Optional<RefreshClaims> verify(String token, Instant now) {
        if (token == null || token.isBlank()) {
            return Optional.empty();
        }
        try {
            Claims claims = tokens.parser(JwtTokenSupport.REFRESH_AUDIENCE, now)
                    .parseSignedClaims(token)
                    .getPayload();
            String jti = claims.getId();
            if (jti == null || jti.isBlank() || claims.getExpiration() == null) {
                return Optional.empty();
            }
            long userId = Long.parseLong(claims.getSubject());
            return Optional.of(new RefreshClaims(userId, jti, claims.getExpiration().toInstant()));
        } catch (RuntimeException exception) {
            return Optional.empty();
        }
    }

    /** Claims of a verified refresh token. */
    public static final class RefreshClaims {

        private final Long userId;
        private final String tokenId;
        private final Instant expiresAt;

        public RefreshClaims(Long userId, String tokenId, Instant expiresAt) {
            this.userId = userId;
            this.tokenId = tokenId;
            this.expiresAt = expiresAt;
        }

        public Long userId() {
            return userId;
        }

        /** The {@code jti} claim: unique per issued refresh token. */
        public String tokenId() {
            return tokenId;
        }

        public Instant expiresAt() {
            return expiresAt;
        }
    }
}
