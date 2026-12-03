package ir.ArkByte.hamyar.auth;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.Date;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import io.jsonwebtoken.Jwts;
import ir.ArkByte.hamyar.auth.service.JwtAccessTokenIssuer;
import ir.ArkByte.hamyar.auth.service.JwtTokenSupport;
import ir.ArkByte.hamyar.support.TestFixtures;
import ir.ArkByte.hamyar.user.domain.RoleName;
import ir.ArkByte.hamyar.user.domain.User;
import tools.jackson.databind.json.JsonMapper;

/**
 * Verification rules of the access token (phase 5/6): a token is accepted only when it is signed
 * with the configured key, names this issuer and the access audience, carries a usable role and is
 * inside its lifetime.
 */
class JwtAccessTokenIssuerTest {

    private static final String SECRET = "test-secret-that-is-long-enough-for-hs256";
    private static final Duration TTL = Duration.ofMinutes(15);
    private static final Instant NOW = TestFixtures.NOW;

    private final JsonMapper json = JsonMapper.builder().build();
    private JwtTokenSupport tokens;
    private JwtAccessTokenIssuer issuer;
    private User user;

    @BeforeEach
    void setUp() {
        tokens = new JwtTokenSupport(SECRET, json);
        issuer = new JwtAccessTokenIssuer(tokens, TTL);
        user = TestFixtures.user(42L, RoleName.PATIENT);
    }

    @Test
    @DisplayName("an issued token verifies and carries the user id, role and expiry")
    void issuedTokenVerifies() {
        String token = issuer.issue(user, NOW);

        Optional<JwtAccessTokenIssuer.TokenClaims> claims = issuer.verify(token, NOW);

        assertTrue(claims.isPresent());
        assertEquals(42L, claims.get().userId());
        assertEquals(RoleName.PATIENT, claims.get().role());
        assertEquals(NOW.plus(TTL), claims.get().expiresAt());
        assertEquals(TTL, issuer.ttl());
        assertEquals(900, issuer.ttlSeconds());
    }

    @Test
    @DisplayName("every role of the API survives the token round trip")
    void everyRoleRoundTrips() {
        for (RoleName role : new RoleName[] {RoleName.PATIENT, RoleName.DOCTOR, RoleName.ADMIN}) {
            User account = TestFixtures.user(42L, role);

            Optional<JwtAccessTokenIssuer.TokenClaims> claims =
                    issuer.verify(issuer.issue(account, NOW), NOW);

            assertTrue(claims.isPresent(), role + " must be accepted");
            assertEquals(role, claims.get().role());
        }
    }

    @Test
    @DisplayName("a token stops working after its expiry")
    void expiredTokenIsRejected() {
        String token = issuer.issue(user, NOW);

        assertTrue(issuer.verify(token, NOW.plus(TTL).plusSeconds(1)).isEmpty());
    }

    @Test
    @DisplayName("a token signed with another key is rejected")
    void foreignSignatureIsRejected() {
        JwtAccessTokenIssuer other = new JwtAccessTokenIssuer(
                new JwtTokenSupport("another-secret-that-is-also-32-bytes!!", json), TTL);

        assertTrue(issuer.verify(other.issue(user, NOW), NOW).isEmpty());
    }

    @Test
    @DisplayName("tampering with the payload invalidates the signature")
    void tamperedPayloadIsRejected() {
        String token = issuer.issue(user, NOW);
        String[] parts = token.split("\\.");
        String elevated = encode("{\"iss\":\"hamyar\",\"aud\":\"" + JwtTokenSupport.ACCESS_AUDIENCE
                + "\",\"sub\":\"42\",\"role\":\"ADMIN\",\"iat\":" + NOW.getEpochSecond()
                + ",\"exp\":" + NOW.plus(TTL).getEpochSecond() + "}");

        assertTrue(issuer.verify(parts[0] + "." + elevated + "." + parts[2], NOW).isEmpty());
    }

    @Test
    @DisplayName("an unsigned token (alg=none) is never accepted")
    void unsignedTokenIsRejected() {
        String header = encode("{\"alg\":\"none\",\"typ\":\"JWT\"}");
        String payload = encode("{\"iss\":\"hamyar\",\"aud\":\"" + JwtTokenSupport.ACCESS_AUDIENCE
                + "\",\"sub\":\"42\",\"role\":\"PATIENT\",\"iat\":" + NOW.getEpochSecond()
                + ",\"exp\":" + NOW.plus(TTL).getEpochSecond() + "}");

        assertTrue(issuer.verify(header + "." + payload + ".", NOW).isEmpty());
        assertTrue(issuer.verify(header + "." + payload, NOW).isEmpty());
    }

    @Test
    @DisplayName("a token of another issuer is rejected even with a valid signature")
    void foreignIssuerIsRejected() {
        String token = tokens.builder()
                .issuer("someone-else")
                .audience().add(JwtTokenSupport.ACCESS_AUDIENCE).and()
                .subject("42")
                .claim("role", RoleName.PATIENT.name())
                .issuedAt(Date.from(NOW))
                .expiration(Date.from(NOW.plus(TTL)))
                .signWith(tokens.key(), Jwts.SIG.HS256)
                .compact();

        assertTrue(issuer.verify(token, NOW).isEmpty());
    }

    @Test
    @DisplayName("an access token of another audience is rejected")
    void foreignAudienceIsRejected() {
        String token = tokens.builder()
                .audience().add(JwtTokenSupport.REFRESH_AUDIENCE).and()
                .subject("42")
                .claim("role", RoleName.PATIENT.name())
                .issuedAt(Date.from(NOW))
                .expiration(Date.from(NOW.plus(TTL)))
                .signWith(tokens.key(), Jwts.SIG.HS256)
                .compact();

        assertTrue(issuer.verify(token, NOW).isEmpty());
    }

    @Test
    @DisplayName("a token issued in the future is rejected")
    void futureIssueInstantIsRejected() {
        String token = tokens.builder()
                .audience().add(JwtTokenSupport.ACCESS_AUDIENCE).and()
                .subject("42")
                .claim("role", RoleName.PATIENT.name())
                .issuedAt(Date.from(NOW.plusSeconds(3600)))
                .expiration(Date.from(NOW.plusSeconds(4500)))
                .signWith(tokens.key(), Jwts.SIG.HS256)
                .compact();

        assertTrue(issuer.verify(token, NOW).isEmpty());
    }

    @Test
    @DisplayName("malformed input is rejected without throwing")
    void malformedTokensAreRejected() {
        assertTrue(issuer.verify(null, NOW).isEmpty());
        assertTrue(issuer.verify("", NOW).isEmpty());
        assertTrue(issuer.verify("abc", NOW).isEmpty());
        assertTrue(issuer.verify("a.b", NOW).isEmpty());
        assertTrue(issuer.verify("!!!.???.$$$", NOW).isEmpty());
    }

    @Test
    @DisplayName("a role that is not in the enum is rejected")
    void unknownRoleIsRejected() {
        String token = tokens.builder()
                .audience().add(JwtTokenSupport.ACCESS_AUDIENCE).and()
                .subject("42")
                .claim("role", "SUPERUSER")
                .issuedAt(Date.from(NOW))
                .expiration(Date.from(NOW.plus(TTL)))
                .signWith(tokens.key(), Jwts.SIG.HS256)
                .compact();

        assertFalse(issuer.verify(token, NOW).isPresent());
    }

    @Test
    @DisplayName("a token without a role is rejected")
    void missingRoleIsRejected() {
        String token = tokens.builder()
                .audience().add(JwtTokenSupport.ACCESS_AUDIENCE).and()
                .subject("42")
                .issuedAt(Date.from(NOW))
                .expiration(Date.from(NOW.plus(TTL)))
                .signWith(tokens.key(), Jwts.SIG.HS256)
                .compact();

        assertTrue(issuer.verify(token, NOW).isEmpty());
    }

    private static String encode(String value) {
        return Base64.getUrlEncoder().withoutPadding()
                .encodeToString(value.getBytes(StandardCharsets.UTF_8));
    }
}
