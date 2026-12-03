package ir.ArkByte.hamyar.auth.service;

import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.time.Instant;
import java.util.Date;
import java.util.Map;

import javax.crypto.SecretKey;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import io.jsonwebtoken.Clock;
import io.jsonwebtoken.JwtBuilder;
import io.jsonwebtoken.JwtParser;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.io.Deserializer;
import io.jsonwebtoken.io.Serializer;
import io.jsonwebtoken.security.Keys;
import tools.jackson.databind.ObjectMapper;

/**
 * The one place that knows how the project signs and reads JWTs: the HMAC key, the issuer name and
 * the JSON adapter.
 *
 * <p>JJWT defaults to discovering a JSON library on the classpath, and its Jackson module still
 * targets Jackson 2 while Spring Boot 4 ships Jackson 3. Rather than adding a second JSON stack,
 * this component hands JJWT a {@link Serializer}/{@link Deserializer} backed by the application's
 * own {@link ObjectMapper}. Signing, parsing, signature comparison and the {@code exp}/{@code nbf}
 * checks all stay inside JJWT; only JSON (de)serialization is delegated.</p>
 *
 * <p>The key comes from {@code hamyar.auth.jwt-secret}. A blank value means an ephemeral 256-bit key
 * per process in development ({@code JwtSecretGuard} refuses that in production); a configured key
 * shorter than the 256 bits HS256 needs is refused outright.</p>
 */
@Component
public class JwtTokenSupport {

    /** {@code iss} of every token this project issues. */
    public static final String ISSUER = "hamyar";

    /** {@code aud} of the access token: the API endpoints accept it. */
    public static final String ACCESS_AUDIENCE = "hamyar-api";

    /** {@code aud} of the refresh token: only the token endpoints accept it. */
    public static final String REFRESH_AUDIENCE = "hamyar-auth";

    /** HS256 wants at least 256 bits of key material. */
    private static final int MIN_SECRET_BYTES = 32;

    private static final Logger log = LoggerFactory.getLogger(JwtTokenSupport.class);

    private final SecretKey key;
    private final Serializer<Map<String, ?>> serializer;
    private final Deserializer<Map<String, ?>> deserializer;

    public JwtTokenSupport(@Value("${hamyar.auth.jwt-secret:}") String configuredSecret,
                           ObjectMapper objectMapper) {
        this.key = signingKey(configuredSecret);
        this.serializer = new JacksonSerializer(objectMapper);
        this.deserializer = new JacksonDeserializer(objectMapper);
    }

    /** The HMAC key both issuers sign and verify with. */
    public SecretKey key() {
        return key;
    }

    /** A builder that already serializes through Jackson 3 and names this issuer. */
    public JwtBuilder builder() {
        return Jwts.builder().json(serializer).issuer(ISSUER);
    }

    /**
     * A parser that accepts only tokens of {@code audience}, signed with this key, issued by this
     * project and still inside their lifetime as of {@code now}.
     */
    public JwtParser parser(String audience, Instant now) {
        return Jwts.parser()
                .json(deserializer)
                .verifyWith(key)
                .requireIssuer(ISSUER)
                .requireAudience(audience)
                .clock(clockAt(now))
                .build();
    }

    private static Clock clockAt(Instant now) {
        return () -> Date.from(now);
    }

    /**
     * JJWT's {@code Keys.hmacShaKeyFor} rejects a key that is too short for HS256, so the check here
     * only turns that into a message that names the property to fix.
     */
    private static SecretKey signingKey(String configuredSecret) {
        if (configuredSecret == null || configuredSecret.isBlank()) {
            byte[] generated = new byte[MIN_SECRET_BYTES];
            new SecureRandom().nextBytes(generated);
            log.warn("hamyar.auth.jwt-secret is not set; using an ephemeral signing key. "
                    + "Tokens will not survive a restart.");
            return Keys.hmacShaKeyFor(generated);
        }
        byte[] secret = configuredSecret.getBytes(StandardCharsets.UTF_8);
        if (secret.length < MIN_SECRET_BYTES) {
            throw new IllegalStateException("hamyar.auth.jwt-secret (HAMYAR_AUTH_JWT_SECRET) must "
                    + "be at least 32 bytes (256 bits) for HS256; it is " + secret.length + " bytes");
        }
        return Keys.hmacShaKeyFor(secret);
    }

    /** Serializes headers and claims with the application's Jackson 3 mapper. */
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
        public void serialize(Map<String, ?> value, java.io.OutputStream out) {
            try {
                out.write(serialize(value));
            } catch (java.io.IOException exception) {
                throw new io.jsonwebtoken.io.SerializationException(
                        "cannot write the JWT JSON to the stream", exception);
            }
        }
    }

    /** Parses headers and claims with the application's Jackson 3 mapper. */
    private static final class JacksonDeserializer implements Deserializer<Map<String, ?>> {

        private final ObjectMapper objectMapper;

        private JacksonDeserializer(ObjectMapper objectMapper) {
            this.objectMapper = objectMapper;
        }

        @Override
        @SuppressWarnings("unchecked")
        public Map<String, ?> deserialize(byte[] bytes) {
            return (Map<String, ?>) objectMapper.readValue(bytes, Map.class);
        }

        @Override
        @SuppressWarnings("unchecked")
        public Map<String, ?> deserialize(Reader reader) {
            return (Map<String, ?>) objectMapper.readValue(reader, Map.class);
        }
    }
}
