package ir.ArkByte.hamyar.auth;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Base64;
import java.util.Optional;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import ir.ArkByte.hamyar.auth.service.JwtAccessTokenIssuer;
import ir.ArkByte.hamyar.support.TestFixtures;
import ir.ArkByte.hamyar.user.domain.RoleName;
import ir.ArkByte.hamyar.user.domain.User;
import tools.jackson.databind.json.JsonMapper;

/**
 * Verification rules of the access token (phase 5/6): a token is accepted only when it is signed
 * with the configured key, declares HS256, names this issuer and is inside its lifetime.
 */
class JwtAccessTokenIssuerTest {

    private static final String SECRET = "test-secret-that-is-long-enough-for-hs256";
    private static final Instant NOW = TestFixtures.NOW;

    private final JsonMapper json = JsonMapper.builder().build();
    private JwtAccessTokenIssuer issuer;
    private User user;

    @BeforeEach
    void setUp() {
        issuer = new JwtAccessTokenIssuer(SECRET, json);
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
        assertEquals(NOW.plusSeconds(JwtAccessTokenIssuer.ACCESS_TOKEN_TTL_SECONDS),
                claims.get().expiresAt());
    }

    @Test
    @DisplayName("a token stops working after its expiry")
    void expiredTokenIsRejected() {
        String token = issuer.issue(user, NOW);

        assertTrue(issuer.verify(token,
                NOW.plusSeconds(JwtAccessTokenIssuer.ACCESS_TOKEN_TTL_SECONDS + 1)).isEmpty());
    }

    @Test
    @DisplayName("a token signed with another key is rejected")
    void foreignSignatureIsRejected() {
        JwtAccessTokenIssuer other =
                new JwtAccessTokenIssuer("another-secret-that-is-also-32-bytes!!", json);

        assertTrue(issuer.verify(other.issue(user, NOW), NOW).isEmpty());
    }

    @Test
    @DisplayName("tampering with the payload invalidates the signature")
    void tamperedPayloadIsRejected() {
        String token = issuer.issue(user, NOW);
        String[] parts = token.split("\\.");
        String elevated = encode("{\"sub\":42,\"role\":\"ADMIN\",\"iss\":\"hamyar\",\"iat\":"
                + NOW.getEpochSecond() + ",\"exp\":" + (NOW.getEpochSecond() + 900) + "}");

        assertTrue(issuer.verify(parts[0] + "." + elevated + "." + parts[2], NOW).isEmpty());
    }

    @Test
    @DisplayName("an unsigned token (alg=none) is never accepted")
    void unsignedTokenIsRejected() {
        String header = encode("{\"alg\":\"none\",\"typ\":\"JWT\"}");
        String payload = encode("{\"sub\":42,\"role\":\"ADMIN\",\"iss\":\"hamyar\",\"iat\":"
                + NOW.getEpochSecond() + ",\"exp\":" + (NOW.getEpochSecond() + 900) + "}");

        assertTrue(issuer.verify(header + "." + payload + ".", NOW).isEmpty());
        assertTrue(issuer.verify(header + "." + payload + "." + sign(header + "." + payload),
                NOW).isEmpty());
    }

    @Test
    @DisplayName("a token of another issuer is rejected even with a valid signature")
    void foreignIssuerIsRejected() {
        assertTrue(issuer.verify(signed(42L, RoleName.PATIENT, "someone-else", NOW,
                NOW.plusSeconds(900)), NOW).isEmpty());
    }

    @Test
    @DisplayName("a token issued in the future is rejected")
    void futureIssueInstantIsRejected() {
        assertTrue(issuer.verify(signed(42L, RoleName.PATIENT, "hamyar", NOW.plusSeconds(3600),
                NOW.plusSeconds(4500)), NOW).isEmpty());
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
        String header = encode("{\"alg\":\"HS256\",\"typ\":\"JWT\"}");
        String payload = encode("{\"sub\":42,\"role\":\"SUPERUSER\",\"iss\":\"hamyar\",\"iat\":"
                + NOW.getEpochSecond() + ",\"exp\":" + (NOW.getEpochSecond() + 900) + "}");
        String token = header + "." + payload + "." + sign(header + "." + payload);

        assertFalse(issuer.verify(token, NOW).isPresent());
    }

    private String signed(Long userId, RoleName role, String issuerName, Instant issuedAt,
                          Instant expiresAt) {
        String header = encode("{\"alg\":\"HS256\",\"typ\":\"JWT\"}");
        String payload = encode("{\"sub\":" + userId + ",\"role\":\"" + role.name()
                + "\",\"iss\":\"" + issuerName + "\",\"iat\":" + issuedAt.getEpochSecond()
                + ",\"exp\":" + expiresAt.getEpochSecond() + "}");
        return header + "." + payload + "." + sign(header + "." + payload);
    }

    private static String encode(String value) {
        return Base64.getUrlEncoder().withoutPadding()
                .encodeToString(value.getBytes(StandardCharsets.UTF_8));
    }

    private static String sign(String signingInput) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(SECRET.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            return Base64.getUrlEncoder().withoutPadding()
                    .encodeToString(mac.doFinal(signingInput.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception exception) {
            throw new IllegalStateException(exception);
        }
    }
}
