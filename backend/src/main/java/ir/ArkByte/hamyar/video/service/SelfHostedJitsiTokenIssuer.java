package ir.ArkByte.hamyar.video.service;

import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.Map;

import javax.crypto.SecretKey;

import org.springframework.stereotype.Component;

import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.io.SerializationException;
import io.jsonwebtoken.io.Serializer;
import io.jsonwebtoken.security.Keys;
import ir.ArkByte.hamyar.video.config.SelfHostedJitsiProperties;
import tools.jackson.databind.ObjectMapper;

/**
 * Signs the HS256 token that lets one participant into one Self-hosted Jitsi room.
 *
 * <p>The claims follow the Self-hosted Jitsi deployment: header {@code alg=HS256} and
 * {@code typ=JWT}; body {@code iss=<App ID>}, {@code aud=jitsi}, {@code sub=<domain>}, one literal
 * {@code room}, {@code iat}/{@code nbf}/{@code exp}, and {@code context} with the user id, a display
 * name, the string {@code "true"} as moderator for the doctor and the feature switches. Recording,
 * transcription, livestreaming and outbound calls are off, and the room is never the {@code *}
 * wildcard.</p>
 *
 * <p>This signer is deliberately separate from both the RS256 JaaS signer and the API token
 * support: it uses only the raw UTF-8 bytes of the shared Jitsi secret, never the JaaS private key
 * or {@code hamyar.auth.jwt-secret}. Nothing here logs a secret, a token or a claim. When
 * self-hosted Jitsi is disabled the constructor loads no key and {@link #issue} refuses.</p>
 */
@Component
public class SelfHostedJitsiTokenIssuer {

    /** Fixed by the Jitsi JWT authentication configuration. */
    public static final String AUDIENCE = "jitsi";

    /** A participant may join with a clock a few seconds behind the server. */
    private static final long NBF_SKEW_SECONDS = 30;

    /** A token is never valid 10 minutes past the end of the visit. */
    private static final long POST_END_SLACK_SECONDS = 600;

    private final SelfHostedJitsiProperties properties;
    private final Serializer<Map<String, ?>> serializer;
    private final SecretKey key;

    public SelfHostedJitsiTokenIssuer(SelfHostedJitsiProperties properties,
                                      ObjectMapper objectMapper) {
        this.properties = properties;
        this.serializer = new JacksonSerializer(objectMapper);
        if (properties.isEnabled()) {
            properties.validate();
            this.key = Keys.hmacShaKeyFor(
                    properties.getAppSecret().getBytes(StandardCharsets.UTF_8));
        } else {
            this.key = null;
        }
    }

    /** Whether signing is configured; the issuer refuses to issue when disabled. */
    public boolean enabled() {
        return key != null;
    }

    /**
     * Signs one short-lived token for one room.
     *
     * @param room           the exact room of the appointment, never {@code *}
     * @param userId         the stable Hamyar user id of the participant
     * @param displayName    the name the other participant sees
     * @param now            the issue instant, taken from the injected clock
     * @param appointmentEnd the end of the visit; caps the lifetime
     * @param moderator      true only for the doctor of the appointment
     */
    public SignedSelfHostedJitsiToken issue(String room, Long userId, String displayName,
                                            Instant now, Instant appointmentEnd,
                                            boolean moderator) {
        if (key == null) {
            throw new IllegalStateException("Self-hosted Jitsi is disabled; set "
                    + "HAMYAR_JITSI_ENABLED=true and the configuration before a token is "
                    + "requested");
        }
        if (room == null || room.isBlank()) {
            throw new IllegalStateException("a Self-hosted Jitsi token needs one concrete room");
        }
        if ("*".equals(room)) {
            throw new IllegalStateException(
                    "a Self-hosted Jitsi token cannot use the wildcard room");
        }
        if (userId == null || userId <= 0) {
            throw new IllegalArgumentException("a Self-hosted Jitsi token needs a valid user id");
        }
        if (displayName == null || displayName.isBlank()) {
            throw new IllegalArgumentException(
                    "a Self-hosted Jitsi token needs a non-blank display name");
        }
        if (now == null) {
            throw new IllegalArgumentException("the token issue time is required");
        }
        if (appointmentEnd == null || appointmentEnd.isBefore(now)) {
            throw new IllegalArgumentException("the appointment end must not be before issue time");
        }

        Instant expiresAt = expiresAt(now, appointmentEnd);
        String token = Jwts.builder()
                .json(serializer)
                .header().type("JWT").and()
                .issuer(properties.getAppId())
                // Self-hosted Jitsi reads `aud` as the literal string "jitsi"; the audience()
                // builder would serialize it as a one-element array.
                .claim("aud", AUDIENCE)
                .subject(properties.getDomain())
                .claim("room", room)
                .claim("context", context(userId, displayName, moderator))
                .issuedAt(Date.from(now))
                .notBefore(Date.from(now.minusSeconds(NBF_SKEW_SECONDS)))
                .expiration(Date.from(expiresAt))
                .signWith(key, Jwts.SIG.HS256)
                .compact();
        return new SignedSelfHostedJitsiToken(token, expiresAt);
    }

    /** The configured lifetime, never past ten minutes after the visit ends. */
    private Instant expiresAt(Instant now, Instant appointmentEnd) {
        Instant configured = now.plusSeconds(properties.getTokenTtlSeconds());
        Instant cap = appointmentEnd.plusSeconds(POST_END_SLACK_SECONDS);
        return configured.isAfter(cap) ? cap : configured;
    }

    /**
     * The {@code context} claim. The moderator flag is the documented string {@code "true"} for
     * the doctor only; the feature switches stay JSON booleans, which Jitsi reads as disabled.
     */
    private static Map<String, Object> context(Long userId, String displayName, boolean moderator) {
        Map<String, Object> user = new LinkedHashMap<>();
        user.put("id", String.valueOf(userId));
        user.put("name", displayName);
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
        context.put("room", Map.of("regex", false));
        return context;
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
