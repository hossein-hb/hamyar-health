package ir.ArkByte.hamyar.auth;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import ir.ArkByte.hamyar.auth.service.JwtAccessTokenIssuer;
import ir.ArkByte.hamyar.auth.service.JwtRefreshTokenIssuer;
import ir.ArkByte.hamyar.auth.service.JwtTokenSupport;
import ir.ArkByte.hamyar.support.TestFixtures;
import ir.ArkByte.hamyar.user.domain.RoleName;
import ir.ArkByte.hamyar.user.domain.User;
import tools.jackson.databind.json.JsonMapper;

/**
 * Rules of the refresh token: it is a signed JWT with a unique {@code jti}, lives far longer than
 * the access token, and can never be mistaken for one.
 */
class JwtRefreshTokenIssuerTest {

    private static final String SECRET = "test-secret-that-is-long-enough-for-hs256";
    private static final Duration ACCESS_TTL = Duration.ofMinutes(15);
    private static final Duration REFRESH_TTL = Duration.ofDays(7);
    private static final Instant NOW = TestFixtures.NOW;

    private final JsonMapper json = JsonMapper.builder().build();
    private JwtTokenSupport tokens;
    private JwtRefreshTokenIssuer issuer;
    private JwtAccessTokenIssuer accessIssuer;
    private User user;

    @BeforeEach
    void setUp() {
        tokens = new JwtTokenSupport(SECRET, json);
        issuer = new JwtRefreshTokenIssuer(tokens, REFRESH_TTL);
        accessIssuer = new JwtAccessTokenIssuer(tokens, ACCESS_TTL);
        user = TestFixtures.user(42L, RoleName.DOCTOR);
    }

    @Test
    @DisplayName("an issued refresh token verifies with its user id, jti and long expiry")
    void issuedTokenVerifies() {
        Optional<JwtRefreshTokenIssuer.RefreshClaims> claims =
                issuer.verify(issuer.issue(user, NOW), NOW);

        assertTrue(claims.isPresent());
        assertEquals(42L, claims.get().userId());
        assertEquals(NOW.plus(REFRESH_TTL), claims.get().expiresAt());
        assertTrue(claims.get().tokenId() != null && !claims.get().tokenId().isBlank(),
                "the token must carry a jti");
    }

    @Test
    @DisplayName("every issue gets its own jti")
    void everyIssueHasItsOwnJti() {
        String first = issuer.verify(issuer.issue(user, NOW), NOW).orElseThrow().tokenId();
        String second = issuer.verify(issuer.issue(user, NOW), NOW).orElseThrow().tokenId();

        assertNotEquals(first, second);
    }

    @Test
    @DisplayName("the refresh token outlives the access token")
    void refreshTokenOutlivesTheAccessToken() {
        assertTrue(issuer.ttl().compareTo(accessIssuer.ttl()) > 0);
        assertEquals(7 * 24 * 60 * 60, issuer.ttl().toSeconds());
    }

    @Test
    @DisplayName("an expired refresh token is rejected")
    void expiredTokenIsRejected() {
        String token = issuer.issue(user, NOW);

        assertTrue(issuer.verify(token, NOW.plus(REFRESH_TTL).plusSeconds(1)).isEmpty());
    }

    @Test
    @DisplayName("a refresh token signed with another key is rejected")
    void foreignSignatureIsRejected() {
        JwtRefreshTokenIssuer other = new JwtRefreshTokenIssuer(
                new JwtTokenSupport("another-secret-that-is-also-32-bytes!!", json), REFRESH_TTL);

        assertTrue(issuer.verify(other.issue(user, NOW), NOW).isEmpty());
    }

    @Test
    @DisplayName("an access token is not accepted as a refresh token")
    void accessTokenIsNotARefreshToken() {
        assertTrue(issuer.verify(accessIssuer.issue(user, NOW), NOW).isEmpty());
    }

    @Test
    @DisplayName("a refresh token is not accepted as an access token")
    void refreshTokenIsNotAnAccessToken() {
        assertTrue(accessIssuer.verify(issuer.issue(user, NOW), NOW).isEmpty());
    }

    @Test
    @DisplayName("tampering with the payload invalidates the refresh token")
    void tamperedPayloadIsRejected() {
        String token = issuer.issue(user, NOW);
        String[] parts = token.split("\\.");
        String otherUser = Base64.getUrlEncoder().withoutPadding().encodeToString(
                ("{\"iss\":\"hamyar\",\"aud\":\"" + JwtTokenSupport.REFRESH_AUDIENCE
                        + "\",\"sub\":\"99\",\"jti\":\"forged\",\"iat\":" + NOW.getEpochSecond()
                        + ",\"exp\":" + NOW.plus(REFRESH_TTL).getEpochSecond() + "}")
                        .getBytes(StandardCharsets.UTF_8));

        assertTrue(issuer.verify(parts[0] + "." + otherUser + "." + parts[2], NOW).isEmpty());
    }

    @Test
    @DisplayName("malformed input is rejected without throwing")
    void malformedTokensAreRejected() {
        assertTrue(issuer.verify(null, NOW).isEmpty());
        assertTrue(issuer.verify("", NOW).isEmpty());
        assertTrue(issuer.verify("not-a-token", NOW).isEmpty());
    }
}
