package ir.ArkByte.hamyar.video;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Base64;
import java.util.Map;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import ir.ArkByte.hamyar.video.config.SelfHostedJitsiProperties;
import ir.ArkByte.hamyar.video.service.SelfHostedJitsiTokenIssuer;
import ir.ArkByte.hamyar.video.service.SignedSelfHostedJitsiToken;
import tools.jackson.databind.json.JsonMapper;

/** Claims and signing of the Self-hosted Jitsi token (HS256 JWT contract). */
class SelfHostedJitsiTokenIssuerTest {

    private static final JsonMapper MAPPER = JsonMapper.builder().build();

    private static final Instant NOW = Instant.parse("2026-11-11T09:00:00Z");
    private static final String DOMAIN = "meet.example.test";
    private static final String APP_ID = "hamyar";
    private static final String SECRET = "0123456789abcdef0123456789abcdef"
            + "0123456789abcdef0123456789abcdef";
    private static final String ROOM = "hamyar-4f4910c3a94b4f6e8d1f0b2c3d4e5f60";

    private static SelfHostedJitsiProperties properties() {
        SelfHostedJitsiProperties properties = new SelfHostedJitsiProperties();
        properties.setEnabled(true);
        properties.setDomain(DOMAIN);
        properties.setAppId(APP_ID);
        properties.setAppSecret(SECRET);
        properties.setTokenTtlSeconds(1800);
        return properties;
    }

    private static SelfHostedJitsiTokenIssuer issuer(SelfHostedJitsiProperties properties) {
        return new SelfHostedJitsiTokenIssuer(properties, MAPPER);
    }

    private static String[] parts(String token) {
        return token.split("\\.");
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> header(String token) {
        return MAPPER.readValue(Base64.getUrlDecoder().decode(parts(token)[0]), Map.class);
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> claims(String token) {
        return MAPPER.readValue(Base64.getUrlDecoder().decode(parts(token)[1]), Map.class);
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> claims(String token, String key) {
        return (Map<String, Object>) claims(token).get(key);
    }

    private static String hmac(String token, String secret) throws Exception {
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
        byte[] signature = mac.doFinal((parts(token)[0] + "." + parts(token)[1])
                .getBytes(StandardCharsets.US_ASCII));
        return Base64.getUrlEncoder().withoutPadding().encodeToString(signature);
    }

    @Test
    @DisplayName("the token is an HS256 JWS with typ JWT and no kid")
    void headerIsHs256WithTypJwt() {
        String token = issuer(properties()).issue(ROOM, 42L, "دکتر مریم", NOW,
                NOW.plusSeconds(1800), true).token();

        Map<String, Object> header = header(token);

        assertEquals("HS256", header.get("alg"));
        assertEquals("JWT", header.get("typ"));
        assertFalse(header.containsKey("kid"));
    }

    @Test
    @DisplayName("the body carries iss=App ID, aud=jitsi, sub=domain and one literal room")
    void bodyCarriesTheSelfHostedClaims() {
        String token = issuer(properties()).issue(ROOM, 42L, "دکتر مریم", NOW,
                NOW.plusSeconds(1800), true).token();

        Map<String, Object> claims = claims(token);

        assertEquals(APP_ID, claims.get("iss"));
        assertEquals("jitsi", claims.get("aud"));
        assertEquals(DOMAIN, claims.get("sub"));
        assertEquals(ROOM, claims.get("room"));
        assertNotEquals("*", claims.get("room"));
    }

    @Test
    @DisplayName("the doctor gets the moderator STRING and the patient gets no moderator claim")
    void doctorAndPatientRolesAreMapped() {
        SelfHostedJitsiTokenIssuer issuer = issuer(properties());
        String doctorToken = issuer.issue(ROOM, 42L, "دکتر مریم", NOW, NOW.plusSeconds(1800), true)
                .token();
        String patientToken = issuer.issue(ROOM, 7L, "سارا", NOW, NOW.plusSeconds(1800), false)
                .token();

        @SuppressWarnings("unchecked")
        Map<String, Object> doctorUser = (Map<String, Object>) claims(doctorToken, "context")
                .get("user");
        assertEquals("42", doctorUser.get("id"));
        assertEquals("دکتر مریم", doctorUser.get("name"));
        assertEquals("true", doctorUser.get("moderator"));

        @SuppressWarnings("unchecked")
        Map<String, Object> patientUser = (Map<String, Object>) claims(patientToken, "context")
                .get("user");
        assertEquals("7", patientUser.get("id"));
        assertEquals("سارا", patientUser.get("name"));
        assertFalse(patientUser.containsKey("moderator"));
    }

    @Test
    @DisplayName("recording, transcription, livestreaming and outbound calls are off")
    void featuresAreDisabled() {
        String token = issuer(properties()).issue(ROOM, 42L, "دکتر مریم", NOW,
                NOW.plusSeconds(1800), true).token();

        Map<String, Object> context = claims(token, "context");
        @SuppressWarnings("unchecked")
        Map<String, Object> features = (Map<String, Object>) context.get("features");

        for (String feature : new String[] {"recording", "transcription", "livestreaming",
                "outbound-call", "sip-outbound-call"}) {
            assertEquals(Boolean.FALSE, features.get(feature), feature);
        }
        @SuppressWarnings("unchecked")
        Map<String, Object> roomPolicy = (Map<String, Object>) context.get("room");
        assertEquals(Boolean.FALSE, roomPolicy.get("regex"));
    }

    @Test
    @DisplayName("iat, nbf and exp follow the approved clock and TTL")
    void timestampsFollowTheContract() {
        String token = issuer(properties()).issue(ROOM, 42L, "دکتر مریم", NOW,
                NOW.plusSeconds(7200), true).token();

        Map<String, Object> claims = claims(token);

        assertEquals(NOW.getEpochSecond(), ((Number) claims.get("iat")).longValue());
        assertEquals(NOW.minusSeconds(30).getEpochSecond(),
                ((Number) claims.get("nbf")).longValue());
        assertEquals(NOW.plusSeconds(1800).getEpochSecond(),
                ((Number) claims.get("exp")).longValue());
    }

    @Test
    @DisplayName("exp is capped at ten minutes past the appointment end")
    void expirationIsCappedByTheVisitEnd() {
        Instant end = NOW.plusSeconds(600);

        SignedSelfHostedJitsiToken token = issuer(properties()).issue(ROOM, 42L, "دکتر مریم",
                NOW, end, true);

        assertEquals(end.plusSeconds(600), token.expiresAt());
        assertEquals(end.plusSeconds(600).getEpochSecond(),
                ((Number) claims(token.token()).get("exp")).longValue());
    }

    @Test
    @DisplayName("the signature verifies independently with the raw UTF-8 secret")
    void signatureVerifiesIndependentlyWithTheRawSecret() throws Exception {
        String token = issuer(properties()).issue(ROOM, 42L, "دکتر مریم", NOW,
                NOW.plusSeconds(1800), true).token();

        assertEquals(hmac(token, SECRET), parts(token)[2]);
    }

    @Test
    @DisplayName("a different secret does not verify the signature")
    void differentSecretFailsVerification() throws Exception {
        String token = issuer(properties()).issue(ROOM, 42L, "دکتر مریم", NOW,
                NOW.plusSeconds(1800), true).token();

        assertNotEquals(hmac(token, "ffffffffffffffffffffffffffffffff"
                + "ffffffffffffffffffffffffffffffff"), parts(token)[2]);
    }

    @Test
    @DisplayName("a disabled integration signs nothing and loads no key")
    void disabledIntegrationRefusesToSign() {
        SelfHostedJitsiProperties properties = new SelfHostedJitsiProperties();
        SelfHostedJitsiTokenIssuer issuer = issuer(properties);

        assertFalse(issuer.enabled());
        assertThrows(IllegalStateException.class, () -> issuer.issue(ROOM, 42L, "دکتر مریم",
                NOW, NOW.plusSeconds(1800), true));
    }

    @Test
    @DisplayName("an enabled issuer rejects missing or invalid configuration without the secret")
    void enabledIssuerRejectsInvalidConfiguration() {
        SelfHostedJitsiProperties noDomain = properties();
        noDomain.setDomain("");
        assertThrows(IllegalStateException.class, () -> issuer(noDomain));

        SelfHostedJitsiProperties noAppId = properties();
        noAppId.setAppId("");
        assertThrows(IllegalStateException.class, () -> issuer(noAppId));

        String shortSecret = "short-secret-value";
        SelfHostedJitsiProperties weakSecret = properties();
        weakSecret.setAppSecret(shortSecret);
        IllegalStateException failure = assertThrows(IllegalStateException.class,
                () -> issuer(weakSecret));
        assertFalse(failure.getMessage().contains(shortSecret));

        SelfHostedJitsiProperties invalidTtl = properties();
        invalidTtl.setTokenTtlSeconds(30);
        assertThrows(IllegalStateException.class, () -> issuer(invalidTtl));

        SelfHostedJitsiProperties invalidHighTtl = properties();
        invalidHighTtl.setTokenTtlSeconds(86_401);
        assertThrows(IllegalStateException.class, () -> issuer(invalidHighTtl));
    }

    @Test
    @DisplayName("null or blank rooms are refused")
    void blankRoomIsRefused() {
        SelfHostedJitsiTokenIssuer issuer = issuer(properties());

        assertThrows(IllegalStateException.class, () -> issuer.issue(null, 42L, "دکتر مریم", NOW,
                NOW.plusSeconds(1800), true));
        assertThrows(IllegalStateException.class, () -> issuer.issue("", 42L, "دکتر مریم", NOW,
                NOW.plusSeconds(1800), true));
        assertThrows(IllegalStateException.class, () -> issuer.issue("   ", 42L, "دکتر مریم",
                NOW, NOW.plusSeconds(1800), true));
    }

    @Test
    @DisplayName("the wildcard room is refused while a normal room is accepted")
    void wildcardRoomIsRefused() {
        SelfHostedJitsiTokenIssuer issuer = issuer(properties());

        assertEquals(ROOM, claims(issuer.issue(ROOM, 42L, "دکتر مریم", NOW,
                NOW.plusSeconds(1800), true).token()).get("room"));

        IllegalStateException failure = assertThrows(IllegalStateException.class,
                () -> issuer.issue("*", 42L, "دکتر مریم", NOW, NOW.plusSeconds(1800), true));
        assertTrue(failure.getMessage().contains("wildcard"));
    }

    @Test
    @DisplayName("invalid user identity and timestamps are refused")
    void invalidIdentityAndTimestampsAreRefused() {
        SelfHostedJitsiTokenIssuer issuer = issuer(properties());

        assertThrows(IllegalArgumentException.class, () -> issuer.issue(ROOM, null, "دکتر مریم",
                NOW, NOW.plusSeconds(1800), true));
        assertThrows(IllegalArgumentException.class, () -> issuer.issue(ROOM, 0L, "دکتر مریم",
                NOW, NOW.plusSeconds(1800), true));
        assertThrows(IllegalArgumentException.class, () -> issuer.issue(ROOM, 42L, null, NOW,
                NOW.plusSeconds(1800), true));
        assertThrows(IllegalArgumentException.class, () -> issuer.issue(ROOM, 42L, "  ", NOW,
                NOW.plusSeconds(1800), true));
        assertThrows(IllegalArgumentException.class, () -> issuer.issue(ROOM, 42L, "دکتر مریم",
                null, NOW.plusSeconds(1800), true));
        assertThrows(IllegalArgumentException.class, () -> issuer.issue(ROOM, 42L, "دکتر مریم",
                NOW, null, true));
        assertThrows(IllegalArgumentException.class, () -> issuer.issue(ROOM, 42L, "دکتر مریم",
                NOW, NOW.minusSeconds(1), true));
    }

    @Test
    @DisplayName("the signed token result hides the JWT text from toString")
    void signedTokenKeepsTheSecretOutOfToString() {
        SignedSelfHostedJitsiToken token = issuer(properties()).issue(ROOM, 42L, "دکتر مریم",
                NOW, NOW.plusSeconds(1800), true);

        assertEquals(NOW.plusSeconds(1800), token.expiresAt());
        assertFalse(token.toString().contains(token.token()));
    }
}
