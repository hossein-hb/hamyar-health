package ir.ArkByte.hamyar.video.service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import ir.ArkByte.hamyar.common.exception.IntegrationUnavailableException;
import ir.ArkByte.hamyar.common.exception.InvalidWebhookSignatureException;
import ir.ArkByte.hamyar.video.config.JaasProperties;

/**
 * Checks the {@code X-Jaas-Signature} header of a JaaS webhook delivery.
 *
 * <p>The documented scheme is {@code t=<unix seconds>,v1=<base64>}, where the signature is
 * {@code HMAC-SHA256(secret, t + "." + rawBody)}. Only {@code v1} is accepted: any other scheme is
 * ignored so an attacker cannot downgrade the check. The body must be the exact received bytes -
 * re-serialising the parsed JSON would change the whitespace and break the match.</p>
 *
 * <p>Both sides of the comparison are the raw HMAC bytes and {@link MessageDigest#isEqual} does the
 * compare, so the answer does not depend on how many leading bytes matched. The timestamp must be
 * inside a configurable window in both directions: a replayed old delivery and a forged future one
 * are both refused.</p>
 */
@Component
public class JaasSignatureVerifier {

    /** Header carrying the timestamp and the signatures. */
    public static final String SIGNATURE_HEADER = "X-Jaas-Signature";

    /** The only signature scheme JaaS documents as live. */
    private static final String LIVE_SCHEME = "v1";

    private static final String TIMESTAMP_KEY = "t";
    private static final String HMAC_ALGORITHM = "HmacSHA256";

    private static final Logger log = LoggerFactory.getLogger(JaasSignatureVerifier.class);

    private final JaasProperties properties;
    private final Clock clock;

    public JaasSignatureVerifier(JaasProperties properties, Clock clock) {
        this.properties = properties;
        this.clock = clock;
    }

    /** True when the endpoint has a secret and can verify anything at all. */
    public boolean isConfigured() {
        return properties.isWebhookConfigured();
    }

    /**
     * Verifies one delivery.
     *
     * @param headerValue the raw {@code X-Jaas-Signature} value, or {@code null} when absent
     * @param rawBody     the request body exactly as received
     * @throws IntegrationUnavailableException when no secret is configured (503)
     * @throws InvalidWebhookSignatureException when the header or the signature is not acceptable (401)
     */
    public void verify(String headerValue, byte[] rawBody) {
        String secret = properties.getWebhookSecret();
        if (secret == null || secret.isBlank()) {
            // Refuse to judge anything without a key: accepting here would accept forged events.
            throw new IntegrationUnavailableException(
                    "سرویس ویدیو برای دریافت رویدادها تنظیم نشده است");
        }
        if (headerValue == null || headerValue.isBlank()) {
            throw reject("missing_header");
        }
        if (rawBody == null) {
            throw reject("missing_body");
        }

        ParsedHeader parsed = parse(headerValue);
        requireFreshTimestamp(parsed.timestamp());

        byte[] expected = hmac(secret, parsed.timestamp() + "." + new String(rawBody, StandardCharsets.UTF_8));
        boolean matched = false;
        for (String candidate : parsed.signatures()) {
            if (MessageDigest.isEqual(expected, decode(candidate))) {
                matched = true;
            }
        }
        if (!matched) {
            throw reject("signature_mismatch");
        }
    }

    /** Splits {@code t=...,v1=...}; the value side may itself contain {@code =} (base64 padding). */
    private static ParsedHeader parse(String headerValue) {
        String timestamp = null;
        List<String> signatures = new ArrayList<>();
        for (String element : headerValue.split(",")) {
            String trimmed = element.trim();
            int separator = trimmed.indexOf('=');
            if (separator <= 0 || separator == trimmed.length() - 1) {
                throw reject("malformed_header");
            }
            String key = trimmed.substring(0, separator).trim();
            String value = trimmed.substring(separator + 1).trim();
            if (TIMESTAMP_KEY.equals(key)) {
                if (timestamp != null) {
                    throw reject("duplicate_timestamp");
                }
                timestamp = value;
            } else if (LIVE_SCHEME.equals(key)) {
                signatures.add(value);
            }
            // Every other scheme is ignored on purpose (no downgrade to an older scheme).
        }
        if (timestamp == null) {
            throw reject("missing_timestamp");
        }
        if (signatures.isEmpty()) {
            throw reject("missing_v1_signature");
        }
        return new ParsedHeader(timestamp, List.copyOf(signatures));
    }

    /** The timestamp is Unix seconds and must be inside the accepted window in both directions. */
    private void requireFreshTimestamp(String timestamp) {
        long sentAt;
        try {
            sentAt = Long.parseLong(timestamp);
        } catch (NumberFormatException exception) {
            throw reject("malformed_timestamp");
        }
        long now = clock.instant().getEpochSecond();
        long tolerance = Math.max(0, properties.getWebhookTimestampToleranceSeconds());
        if (sentAt < now - tolerance) {
            throw reject("expired_timestamp");
        }
        if (sentAt > now + tolerance) {
            throw reject("future_timestamp");
        }
    }

    private static byte[] hmac(String secret, String signedPayload) {
        try {
            Mac mac = Mac.getInstance(HMAC_ALGORITHM);
            mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), HMAC_ALGORITHM));
            return mac.doFinal(signedPayload.getBytes(StandardCharsets.UTF_8));
        } catch (NoSuchAlgorithmException | java.security.InvalidKeyException exception) {
            // HmacSHA256 is mandatory in every JRE; a failure here is a broken runtime, not a bad caller.
            throw new IllegalStateException("HmacSHA256 is not available", exception);
        }
    }

    private static byte[] decode(String candidate) {
        try {
            return Base64.getDecoder().decode(candidate);
        } catch (IllegalArgumentException exception) {
            throw reject("invalid_base64");
        }
    }

    private static InvalidWebhookSignatureException reject(String reason) {
        log.info("jaas webhook rejected: {}", reason);
        return new InvalidWebhookSignatureException(reason);
    }

    private record ParsedHeader(String timestamp, List<String> signatures) {
    }
}
