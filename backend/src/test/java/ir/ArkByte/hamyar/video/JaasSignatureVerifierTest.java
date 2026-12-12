package ir.ArkByte.hamyar.video;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Base64;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import ir.ArkByte.hamyar.common.exception.IntegrationUnavailableException;
import ir.ArkByte.hamyar.common.exception.InvalidWebhookSignatureException;
import ir.ArkByte.hamyar.video.config.JaasProperties;
import ir.ArkByte.hamyar.video.service.JaasSignatureVerifier;

/**
 * The signature contract of {@code POST /webhooks/jaas}: the documented
 * {@code t=<seconds>,v1=<base64 HMAC-SHA256>} header over {@code t + "." + rawBody}.
 *
 * <p>These cases are the difference between "the event is from JaaS" and "an attacker sent it", so
 * every accepted variant and every refusal is pinned here.</p>
 */
class JaasSignatureVerifierTest {

    private static final String SECRET = "whsec_test_only_secret_value";
    private static final Instant NOW = Instant.parse("2026-12-10T10:00:00Z");
    private static final String BODY =
            "{\"eventType\":\"PARTICIPANT_JOINED\",\"sessionId\":\"s-1\",\"timestamp\":1765360800000,"
                    + "\"fqn\":\"vpaas-magic-cookie-test/room-a\",\"idempotencyKey\":\"k-1\","
                    + "\"customerId\":\"c-1\",\"data\":{\"id\":\"user-1\"}}";

    private JaasProperties properties;
    private JaasSignatureVerifier verifier;

    @BeforeEach
    void setUp() {
        properties = new JaasProperties();
        properties.setWebhookSecret(SECRET);
        properties.setWebhookTimestampToleranceSeconds(300);
        verifier = new JaasSignatureVerifier(properties, Clock.fixed(NOW, ZoneOffset.UTC));
    }

    @Test
    @DisplayName("a correctly signed delivery is accepted")
    void validSignatureIsAccepted() {
        String header = header(NOW.getEpochSecond(), SECRET, BODY);

        assertDoesNotThrow(() -> verifier.verify(header, bytes(BODY)));
    }

    @Test
    @DisplayName("a signature computed with another secret is refused")
    void wrongSecretIsRefused() {
        String header = header(NOW.getEpochSecond(), "whsec_someone_else", BODY);

        assertEquals("signature_mismatch",
                assertThrows(InvalidWebhookSignatureException.class,
                        () -> verifier.verify(header, bytes(BODY))).getReason());
    }

    @Test
    @DisplayName("a body changed after signing is refused")
    void tamperedBodyIsRefused() {
        String header = header(NOW.getEpochSecond(), SECRET, BODY);

        assertEquals("signature_mismatch",
                assertThrows(InvalidWebhookSignatureException.class,
                        () -> verifier.verify(header, bytes(BODY.replace("room-a", "room-b"))))
                        .getReason());
    }

    @Test
    @DisplayName("a missing header is refused")
    void missingHeaderIsRefused() {
        assertEquals("missing_header",
                assertThrows(InvalidWebhookSignatureException.class,
                        () -> verifier.verify(null, bytes(BODY))).getReason());
    }

    @Test
    @DisplayName("a header that is not a list of key=value pairs is refused")
    void malformedHeaderIsRefused() {
        assertEquals("malformed_header",
                assertThrows(InvalidWebhookSignatureException.class,
                        () -> verifier.verify("not-a-signature", bytes(BODY))).getReason());
    }

    @Test
    @DisplayName("a header with no v1 scheme is refused, so no older scheme can be forced")
    void unsupportedSchemeIsRefused() {
        String header = "t=" + NOW.getEpochSecond() + ",v0=" + signature(NOW.getEpochSecond(), SECRET, BODY);

        assertEquals("missing_v1_signature",
                assertThrows(InvalidWebhookSignatureException.class,
                        () -> verifier.verify(header, bytes(BODY))).getReason());
    }

    @Test
    @DisplayName("a header without the timestamp is refused")
    void missingTimestampIsRefused() {
        String header = "v1=" + signature(NOW.getEpochSecond(), SECRET, BODY);

        assertEquals("missing_timestamp",
                assertThrows(InvalidWebhookSignatureException.class,
                        () -> verifier.verify(header, bytes(BODY))).getReason());
    }

    @Test
    @DisplayName("a timestamp too far in the past is refused (replay)")
    void expiredTimestampIsRefused() {
        long old = NOW.getEpochSecond() - 301;
        String header = header(old, SECRET, BODY);

        assertEquals("expired_timestamp",
                assertThrows(InvalidWebhookSignatureException.class,
                        () -> verifier.verify(header, bytes(BODY))).getReason());
    }

    @Test
    @DisplayName("a timestamp too far in the future is refused")
    void futureTimestampIsRefused() {
        long future = NOW.getEpochSecond() + 301;
        String header = header(future, SECRET, BODY);

        assertEquals("future_timestamp",
                assertThrows(InvalidWebhookSignatureException.class,
                        () -> verifier.verify(header, bytes(BODY))).getReason());
    }

    @Test
    @DisplayName("a timestamp at the edge of the window is still accepted")
    void timestampAtTheWindowEdgeIsAccepted() {
        String header = header(NOW.getEpochSecond() - 300, SECRET, BODY);

        assertDoesNotThrow(() -> verifier.verify(header, bytes(BODY)));
    }

    @Test
    @DisplayName("a signature that is not valid Base64 is refused")
    void invalidBase64IsRefused() {
        String header = "t=" + NOW.getEpochSecond() + ",v1=***not-base64***";

        assertEquals("invalid_base64",
                assertThrows(InvalidWebhookSignatureException.class,
                        () -> verifier.verify(header, bytes(BODY))).getReason());
    }

    @Test
    @DisplayName("a non-numeric timestamp is refused")
    void nonNumericTimestampIsRefused() {
        String header = "t=soon,v1=" + signature(0, SECRET, BODY);

        assertEquals("malformed_timestamp",
                assertThrows(InvalidWebhookSignatureException.class,
                        () -> verifier.verify(header, bytes(BODY))).getReason());
    }

    @Test
    @DisplayName("one valid v1 signature among several is enough")
    void oneValidSignatureAmongSeveralIsAccepted() {
        String valid = signature(NOW.getEpochSecond(), SECRET, BODY);
        String rotated = signature(NOW.getEpochSecond(), "whsec_previous", BODY);
        String header = "t=" + NOW.getEpochSecond() + ",v1=" + rotated + ",v1=" + valid;

        assertDoesNotThrow(() -> verifier.verify(header, bytes(BODY)));
    }

    @Test
    @DisplayName("a change in the first byte or the last byte of the signature is refused alike")
    void comparisonDoesNotLeakTheMatchingPrefix() {
        byte[] expected = Base64.getDecoder().decode(
                signature(NOW.getEpochSecond(), SECRET, BODY));
        byte[] firstByte = expected.clone();
        firstByte[0] ^= 0x01;
        byte[] lastByte = expected.clone();
        lastByte[lastByte.length - 1] ^= 0x01;

        for (byte[] candidate : new byte[][]{firstByte, lastByte}) {
            String header = "t=" + NOW.getEpochSecond() + ",v1=" + Base64.getEncoder().encodeToString(candidate);
            assertEquals("signature_mismatch",
                    assertThrows(InvalidWebhookSignatureException.class,
                            () -> verifier.verify(header, bytes(BODY))).getReason());
        }
    }

    @Test
    @DisplayName("without a configured secret nothing is accepted, and the answer is 503")
    void blankSecretRefusesEverything() {
        properties.setWebhookSecret("");

        assertThrows(IntegrationUnavailableException.class,
                () -> verifier.verify(header(NOW.getEpochSecond(), SECRET, BODY), bytes(BODY)));
    }

    private static String header(long timestamp, String secret, String body) {
        return "t=" + timestamp + ",v1=" + signature(timestamp, secret, body);
    }

    private static String signature(long timestamp, String secret, String body) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            byte[] digest = mac.doFinal((timestamp + "." + body).getBytes(StandardCharsets.UTF_8));
            return Base64.getEncoder().encodeToString(digest);
        } catch (Exception exception) {
            throw new IllegalStateException(exception);
        }
    }

    private static byte[] bytes(String value) {
        return value.getBytes(StandardCharsets.UTF_8);
    }
}
