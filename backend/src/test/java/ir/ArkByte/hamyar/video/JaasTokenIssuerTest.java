package ir.ArkByte.hamyar.video;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;
import java.security.Signature;
import java.time.Instant;
import java.util.Base64;
import java.util.Map;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import ir.ArkByte.hamyar.support.TestJaasKeys;
import ir.ArkByte.hamyar.video.config.JaasProperties;
import ir.ArkByte.hamyar.video.service.JaasTokenIssuer;
import ir.ArkByte.hamyar.video.service.SignedJaasToken;
import tools.jackson.databind.json.JsonMapper;

/** Claims and signing of the JaaS token (JaaS JWT contract). */
class JaasTokenIssuerTest {

    private static final JsonMapper MAPPER = JsonMapper.builder().build();

    private static final Instant NOW = Instant.parse("2026-11-11T09:00:00Z");
    private static final String APP_ID = "vpaas-magic-cookie-1fc542a3e4414a44b2611668195e2bfe";
    private static final String API_KEY_ID = APP_ID + "/4f4910";
    private static final String ROOM = "hamyar-4f4910c3a94b4f6e8d1f0b2c3d4e5f60";

    private static JaasProperties properties() {
        JaasProperties properties = new JaasProperties();
        properties.setEnabled(true);
        properties.setAppId(APP_ID);
        properties.setApiKeyId(API_KEY_ID);
        properties.setPrivateKey(TestJaasKeys.pem());
        properties.setJwtTtlSeconds(1800);
        return properties;
    }

    private static JaasTokenIssuer issuer(JaasProperties properties) {
        return new JaasTokenIssuer(properties, MAPPER);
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

    @Test
    @DisplayName("the token is an RS256 JWS with the API key id as kid and typ JWT")
    void headerIsRs256WithTheKeyId() {
        String token = issuer(properties()).issue(ROOM, 42L, "دکتر مریم", NOW,
                NOW.plusSeconds(1800), true).token();

        Map<String, Object> header = header(token);

        assertEquals("RS256", header.get("alg"));
        assertEquals(API_KEY_ID, header.get("kid"));
        assertEquals("JWT", header.get("typ"));
    }

    @Test
    @DisplayName("the body carries aud=jitsi, iss=chat, sub=App ID and one literal room")
    void bodyCarriesTheJaasClaims() {
        String token = issuer(properties()).issue(ROOM, 42L, "دکتر مریم", NOW,
                NOW.plusSeconds(1800), true).token();

        Map<String, Object> claims = claims(token);

        assertEquals("jitsi", claims.get("aud"));
        assertEquals("chat", claims.get("iss"));
        assertEquals(APP_ID, claims.get("sub"));
        assertEquals(ROOM, claims.get("room"));
        assertNotEquals("*", claims.get("room"));
    }

    @Test
    @DisplayName("the user block carries the stable user id and the moderator STRING of the docs")
    void userBlockCarriesTheIdentity() {
        JaasTokenIssuer issuer = issuer(properties());
        String doctorToken = issuer.issue(ROOM, 42L, "دکتر مریم", NOW, NOW.plusSeconds(1800), true)
                .token();
        String patientToken = issuer.issue(ROOM, 7L, "سارا", NOW, NOW.plusSeconds(1800), false)
                .token();

        Map<String, Object> doctor = claims(doctorToken, "context");
        @SuppressWarnings("unchecked")
        Map<String, Object> doctorUser = (Map<String, Object>) doctor.get("user");
        assertEquals("42", doctorUser.get("id"));
        assertEquals("دکتر مریم", doctorUser.get("name"));
        assertEquals("true", doctorUser.get("moderator"));

        @SuppressWarnings("unchecked")
        Map<String, Object> patientUser = (Map<String, Object>) claims(patientToken, "context")
                .get("user");
        assertEquals("7", patientUser.get("id"));
        // The docs define a missing moderator as "no moderator permissions".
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

        assertEquals(Boolean.FALSE, features.get("recording"));
        assertEquals(Boolean.FALSE, features.get("transcription"));
        assertEquals(Boolean.FALSE, features.get("livestreaming"));
        assertEquals(Boolean.FALSE, features.get("outbound-call"));
        assertEquals(Boolean.FALSE, features.get("sip-outbound-call"));
        @SuppressWarnings("unchecked")
        Map<String, Object> roomPolicy = (Map<String, Object>) context.get("room");
        assertEquals(Boolean.FALSE, roomPolicy.get("regex"));
    }

    @Test
    @DisplayName("the feature switches are booleans, which Jitsi reads as disabled")
    void featuresKeepBooleanTypes() {
        String token = issuer(properties()).issue(ROOM, 42L, "دکتر مریم", NOW,
                NOW.plusSeconds(1800), true).token();

        @SuppressWarnings("unchecked")
        Map<String, Object> features = (Map<String, Object>) claims(token, "context")
                .get("features");

        for (String feature : new String[]{"recording", "transcription", "livestreaming",
                "outbound-call", "sip-outbound-call"}) {
            assertEquals(Boolean.FALSE, features.get(feature), feature);
        }
    }

    @Test
    @DisplayName("an early join with the default TTL still expires ten minutes after the visit")
    void defaultTtlIsCappedByTheVisitEnd() {
        JaasProperties properties = properties();
        properties.setJwtTtlSeconds(3600);
        Instant end = NOW.plusSeconds(45 * 60);

        SignedJaasToken token = issuer(properties).issue(ROOM, 42L, "دکتر مریم", NOW, end, true);

        assertEquals(end.plusSeconds(600), token.expiresAt());
        assertEquals(end.plusSeconds(600).getEpochSecond(),
                ((Number) claims(token.token()).get("exp")).longValue());
    }

    @Test
    @DisplayName("exp follows the configured lifetime and nbf tolerates a slow clock")
    void lifetimeFollowsTheConfiguration() {
        String token = issuer(properties()).issue(ROOM, 42L, "دکتر مریم", NOW,
                NOW.plusSeconds(7200), true).token();

        Map<String, Object> claims = claims(token);

        assertEquals(NOW.plusSeconds(1800).getEpochSecond(), ((Number) claims.get("exp")).longValue());
        assertEquals(NOW.minusSeconds(30).getEpochSecond(), ((Number) claims.get("nbf")).longValue());
    }

    @Test
    @DisplayName("exp never reaches more than ten minutes past the end of the visit")
    void lifetimeIsCappedByTheAppointmentEnd() {
        String token = issuer(properties()).issue(ROOM, 42L, "دکتر مریم", NOW,
                NOW.plusSeconds(600), true).token();

        Map<String, Object> claims = claims(token);

        assertEquals(NOW.plusSeconds(1200).getEpochSecond(), ((Number) claims.get("exp")).longValue());
    }

    @Test
    @DisplayName("the signature verifies with the matching public key and nothing else")
    void signatureVerifiesWithThePublicKey() throws Exception {
        String token = issuer(properties()).issue(ROOM, 42L, "دکتر مریم", NOW,
                NOW.plusSeconds(1800), true).token();

        String signingInput = parts(token)[0] + "." + parts(token)[1];
        Signature verifier = Signature.getInstance("SHA256withRSA");
        verifier.initVerify(TestJaasKeys.keyPair().getPublic());
        verifier.update(signingInput.getBytes(StandardCharsets.US_ASCII));
        assertEquals(API_KEY_ID, header(token).get("kid"));
        assertTrue(verifier.verify(Base64.getUrlDecoder().decode(parts(token)[2])));

        Signature otherKey = Signature.getInstance("SHA256withRSA");
        otherKey.initVerify(TestJaasKeys.keyPair().getPublic());
        otherKey.update((signingInput + "x").getBytes(StandardCharsets.US_ASCII));
        assertFalse(otherKey.verify(Base64.getUrlDecoder().decode(parts(token)[2])));
    }

    @Test
    @DisplayName("a PEM whose line breaks arrived as backslash-n still loads")
    void escapedLineBreaksAreAccepted() {
        JaasProperties properties = properties();
        properties.setPrivateKey(TestJaasKeys.singleLinePem());

        String token = issuer(properties).issue(ROOM, 42L, "دکتر مریم", NOW,
                NOW.plusSeconds(1800), true).token();

        assertEquals(API_KEY_ID, header(token).get("kid"));
    }

    @Test
    @DisplayName("a disabled integration signs nothing and loads no key")
    void disabledIntegrationRefusesToSign() {
        JaasProperties properties = new JaasProperties();
        JaasTokenIssuer issuer = issuer(properties);

        assertFalse(issuer.enabled());
        assertThrows(IllegalStateException.class, () -> issuer.issue(ROOM, 42L, "دکتر مریم", NOW,
                NOW.plusSeconds(1800), true));
    }

    @Test
    @DisplayName("a missing private key stops the start instead of signing an anonymous token")
    void missingPrivateKeyFailsFast() {
        JaasProperties properties = properties();
        properties.setPrivateKey("");

        IllegalStateException failure = assertThrows(IllegalStateException.class,
                () -> issuer(properties));

        assertTrue(failure.getMessage().contains("JAAS_PRIVATE_KEY"));
    }

    @Test
    @DisplayName("a malformed or PKCS#1 key is a configuration error")
    void malformedPrivateKeyFailsFast() {
        JaasProperties notBase64 = properties();
        notBase64.setPrivateKey("-----BEGIN PRIVATE KEY-----\nnot base64!\n-----END PRIVATE KEY-----");
        assertThrows(IllegalStateException.class, () -> issuer(notBase64));

        JaasProperties derived = properties();
        derived.setPrivateKey("-----BEGIN RSA PRIVATE KEY-----\nMIIB\n-----END PRIVATE KEY-----");
        IllegalStateException failure = assertThrows(IllegalStateException.class,
                () -> issuer(derived));
        assertTrue(failure.getMessage().contains("PKCS#8"));
    }

    @Test
    @DisplayName("a missing App ID or key id stops the start")
    void missingIdentifiersFailFast() {
        JaasProperties noAppId = properties();
        noAppId.setAppId("");
        assertThrows(IllegalStateException.class, () -> issuer(noAppId));

        JaasProperties noKeyId = properties();
        noKeyId.setApiKeyId("");
        assertThrows(IllegalStateException.class, () -> issuer(noKeyId));
    }

    @Test
    @DisplayName("the issued token exposes its expiry but never the token text")
    void signedTokenKeepsTheSecretOutOfToString() {
        SignedJaasToken token = issuer(properties()).issue(ROOM, 42L, "دکتر مریم", NOW,
                NOW.plusSeconds(1800), true);

        assertEquals(NOW.plusSeconds(1800), token.expiresAt());
        assertFalse(token.toString().contains(token.token()));
    }

    @Test
    @DisplayName("a blank room is refused: no token may open every room")
    void blankRoomIsRefused() {
        assertThrows(IllegalStateException.class, () -> issuer(properties())
                .issue("", 42L, "دکتر مریم", NOW, NOW.plusSeconds(1800), true));
    }
}
