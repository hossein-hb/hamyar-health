package ir.ArkByte.hamyar.video.service;

import java.io.IOException;
import java.io.OutputStream;
import java.security.GeneralSecurityException;
import java.security.KeyFactory;
import java.security.interfaces.RSAPrivateKey;
import java.security.spec.PKCS8EncodedKeySpec;
import java.time.Instant;
import java.util.Base64;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.Map;

import org.springframework.stereotype.Component;

import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.io.SerializationException;
import io.jsonwebtoken.io.Serializer;
import ir.ArkByte.hamyar.video.config.JaasProperties;
import tools.jackson.databind.ObjectMapper;

/**
 * Signs the RS256 token that lets one participant into one JaaS room.
 *
 * <p>The claims follow the JaaS contract: header {@code alg=RS256}, {@code kid} and {@code typ=JWT};
 * body {@code aud=jitsi}, {@code iss=chat}, {@code sub=<App ID>}, one literal {@code room},
 * {@code iat}/{@code nbf}/{@code exp}, and {@code context} with the user id, a display name, the
 * string {@code "true"} as moderator for the doctor and the feature switches. Recording,
 * transcription, livestreaming and outbound calls are off, and the room is never the {@code *}
 * wildcard.</p>
 *
 * <p>This signer is deliberately separate from {@link ir.ArkByte.hamyar.auth.service.JwtTokenSupport}:
 * the API tokens use HS256 with the project's own key and issuer, while JaaS uses an RSA key and the
 * third party's {@code iss}/{@code aud} values. Sharing one key or issuer would let a JaaS token look
 * like an API token and the other way round.</p>
 *
 * <p>Nothing here logs a key, a token or a claim. When JaaS is disabled the constructor loads no key
 * and {@link #issue} refuses, so a misconfigured request cannot silently produce an unsigned token.</p>
 */
@Component
public class JaasTokenIssuer {

    /** Fixed by the JaaS contract. */
    public static final String ISSUER = "chat";

    /** Fixed by the JaaS contract. */
    public static final String AUDIENCE = "jitsi";

    /** A participant may join with a clock a few seconds behind the server. */
    private static final long NBF_SKEW_SECONDS = 30;

    /** A token is never valid 10 minutes past the end of the visit. */
    private static final long POST_END_SLACK_SECONDS = 600;

    private static final long MIN_TTL_SECONDS = 60;
    private static final long MAX_TTL_SECONDS = 86_400;

    private final JaasProperties properties;
    private final Serializer<Map<String, ?>> serializer;
    private final RSAPrivateKey privateKey;

    public JaasTokenIssuer(JaasProperties properties, ObjectMapper objectMapper) {
        this.properties = properties;
        this.serializer = new JacksonSerializer(objectMapper);
        this.privateKey = properties.isEnabled() ? load(properties) : null;
    }

    /** Whether signing is configured; the session endpoint asks before it offers a token. */
    public boolean enabled() {
        return privateKey != null;
    }

    /**
     * Signs one short-lived token for one room.
     *
     * @param room              the exact room of the appointment, never {@code *}
     * @param userId            the stable Hamyar user id of the participant
     * @param displayName       the name the other participant sees
     * @param now               the issue instant, taken from the injected clock
     * @param appointmentEnd    the end of the visit; caps the lifetime
     * @param moderator         true only for the doctor of the appointment
     */
    public SignedJaasToken issue(String room, Long userId, String displayName, Instant now,
                                 Instant appointmentEnd, boolean moderator) {
        if (privateKey == null) {
            throw new IllegalStateException("JaaS is disabled; set JAAS_ENABLED=true and the "
                    + "credentials before a token is requested");
        }
        if (room == null || room.isBlank()) {
            throw new IllegalStateException("a JaaS token needs one concrete room");
        }
        Instant expiresAt = expiresAt(now, appointmentEnd);

        String token = Jwts.builder()
                .json(serializer)
                .header().keyId(properties.getApiKeyId()).type("JWT").and()
                .issuer(ISSUER)
                // JaaS reads `aud` as the literal string "jitsi"; the audience() builder would
                // serialize it as a one-element array, which the room service does not expect.
                .claim("aud", AUDIENCE)
                .subject(properties.getAppId())
                .claim("room", room)
                .claim("context", context(userId, displayName, moderator))
                .issuedAt(Date.from(now))
                .notBefore(Date.from(now.minusSeconds(NBF_SKEW_SECONDS)))
                .expiration(Date.from(expiresAt))
                .signWith(privateKey, Jwts.SIG.RS256)
                .compact();
        return new SignedJaasToken(token, expiresAt);
    }

    /** The configured lifetime, never past ten minutes after the visit ends. */
    private Instant expiresAt(Instant now, Instant appointmentEnd) {
        Instant configured = now.plusSeconds(properties.getJwtTtlSeconds());
        if (appointmentEnd == null) {
            return configured;
        }
        Instant cap = appointmentEnd.plusSeconds(POST_END_SLACK_SECONDS);
        return configured.isAfter(cap) ? cap : configured;
    }

    /**
     * The {@code context} claim.
     *
     * <p>{@code user.moderator} is the documented <b>string</b> {@code "true"}; it is absent for the
     * patient, which the documentation defines as "no moderator permissions". A JSON {@code true}
     * would also work today, but the documented form is what the room service is written against, and
     * it cannot be mistaken for a truthy value in the Lua side.</p>
     *
     * <p>The feature switches stay JSON booleans. Jitsi reads them as
     * {@code String(value) === "true"}, so {@code false} disables the feature; a string like
     * {@code "false"} would be truthy in Lua and could switch a feature on.</p>
     */
    private static Map<String, Object> context(Long userId, String displayName, boolean moderator) {
        Map<String, Object> user = new LinkedHashMap<>();
        user.put("id", String.valueOf(userId));
        user.put("name", displayName == null || displayName.isBlank() ? "Hamyar" : displayName);
        if (moderator) {
            user.put("moderator", "true");
        }

        Map<String, Object> features = new LinkedHashMap<>();
        features.put("recording", false);
        features.put("transcription", false);
        features.put("livestreaming", false);
        features.put("outbound-call", false);
        features.put("sip-outbound-call", false);

        Map<String, Object> context = new LinkedHashMap<>();
        context.put("user", user);
        context.put("features", features);
        // The room is compared literally, not as a Lua pattern.
        context.put("room", Map.of("regex", false));
        return context;
    }

    private static RSAPrivateKey load(JaasProperties properties) {
        requirePresent(properties.getAppId(), "JAAS_APP_ID");
        requirePresent(properties.getApiKeyId(), "JAAS_API_KEY_ID");
        long ttl = properties.getJwtTtlSeconds();
        if (ttl < MIN_TTL_SECONDS || ttl > MAX_TTL_SECONDS) {
            throw new IllegalStateException("JAAS_JWT_TTL_SECONDS must be between "
                    + MIN_TTL_SECONDS + " and " + MAX_TTL_SECONDS + "; it is " + ttl);
        }
        return parsePrivateKey(properties.getPrivateKey());
    }

    private static void requirePresent(String value, String variable) {
        if (value == null || value.isBlank()) {
            throw new IllegalStateException(variable + " must be set when JAAS_ENABLED=true");
        }
    }

    /**
     * Reads a PKCS#8 PEM RSA key. A value that arrived through an environment variable often keeps
     * its line breaks as the two characters {@code \n}; both forms are accepted.
     */
    static RSAPrivateKey parsePrivateKey(String pem) {
        if (pem == null || pem.isBlank()) {
            throw new IllegalStateException("JAAS_PRIVATE_KEY must be set when JAAS_ENABLED=true");
        }
        String normalized = pem.replace("\\n", "\n").replace("\r", "");
        if (normalized.contains("BEGIN RSA PRIVATE KEY")) {
            throw new IllegalStateException("JAAS_PRIVATE_KEY must be a PKCS#8 key "
                    + "(-----BEGIN PRIVATE KEY-----); convert it with "
                    + "'openssl pkcs8 -topk8 -nocrypt'");
        }
        String base64 = normalized
                .replace("-----BEGIN PRIVATE KEY-----", "")
                .replace("-----END PRIVATE KEY-----", "")
                .replaceAll("\\s", "");
        if (base64.isEmpty()) {
            throw new IllegalStateException("JAAS_PRIVATE_KEY carries no key material");
        }
        byte[] der;
        try {
            der = Base64.getDecoder().decode(base64);
        } catch (IllegalArgumentException exception) {
            throw new IllegalStateException("JAAS_PRIVATE_KEY is not valid base64", exception);
        }
        try {
            return (RSAPrivateKey) KeyFactory.getInstance("RSA")
                    .generatePrivate(new PKCS8EncodedKeySpec(der));
        } catch (GeneralSecurityException | ClassCastException exception) {
            throw new IllegalStateException("JAAS_PRIVATE_KEY is not a PKCS#8 RSA private key",
                    exception);
        }
    }

    /** Serializes headers and claims with the application's Jackson 3 mapper; JJWT needs one. */
    private static final class JacksonSerializer implements Serializer<Map<String, ?>> {

        private final ObjectMapper objectMapper;

        private JacksonSerializer(ObjectMapper objectMapper) {
            this.objectMapper = objectMapper;
        }

        @Override
        public byte[] serialize(Map<String, ?> value) {
            return objectMapper.writeValueAsBytes(value);
        }

        @Override
        public void serialize(Map<String, ?> value, OutputStream out) {
            try {
                out.write(serialize(value));
            } catch (IOException exception) {
                throw new SerializationException(
                        "cannot write the JWT JSON to the stream", exception);
            }
        }
    }

}
