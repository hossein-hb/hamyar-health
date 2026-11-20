package ir.ArkByte.hamyar.auth.service;

import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Instant;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import ir.ArkByte.hamyar.user.domain.RoleName;
import ir.ArkByte.hamyar.user.domain.User;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/**
 * Issues and verifies the stateless 15-minute access token of API v2 (phase 5).
 *
 * <p>The project has no JWT library in {@code pom.xml}, so the compact serialization is built here:
 * an HS256 JWS over the minimal claim set {@code sub}, {@code role}, {@code iss}, {@code iat} and
 * {@code exp}. No personal data beyond the user id and the role is embedded (ERD D15).</p>
 *
 * <p>Verification is strict: the header must say {@code HS256} (so {@code none} and algorithm
 * confusion are refused), the signature is compared in constant time over the raw HMAC bytes, and
 * the issuer, expiry and issue instant are checked. Everything is parsed with Jackson - the payload
 * is JSON, so no hand-written pattern matches it.</p>
 *
 * <p>The signing key comes from {@code hamyar.auth.jwt-secret}. In development an absent key means
 * an ephemeral 256-bit key per process; production refuses to start without a strong one
 * ({@code JwtSecretGuard}).</p>
 */
@Component
public class JwtAccessTokenIssuer {

    /** Access-token lifetime documented by API v2 (15 minutes). */
    public static final int ACCESS_TOKEN_TTL_SECONDS = 900;

    /** Tolerated clock skew for a token that claims to be issued in the future. */
    private static final long CLOCK_SKEW_SECONDS = 60;

    private static final String HMAC_ALGORITHM = "HmacSHA256";
    private static final String REQUIRED_ALGORITHM = "HS256";
    private static final String ISSUER = "hamyar";

    private static final Logger log = LoggerFactory.getLogger(JwtAccessTokenIssuer.class);
    private static final Base64.Encoder BASE64_URL = Base64.getUrlEncoder().withoutPadding();
    private static final Base64.Decoder BASE64_URL_DECODER = Base64.getUrlDecoder();

    private final byte[] secret;
    private final ObjectMapper objectMapper;

    public JwtAccessTokenIssuer(@Value("${hamyar.auth.jwt-secret:}") String configuredSecret,
                                ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
        if (configuredSecret == null || configuredSecret.isBlank()) {
            byte[] generated = new byte[32];
            new SecureRandom().nextBytes(generated);
            this.secret = generated;
            log.warn("hamyar.auth.jwt-secret is not set; using an ephemeral signing key. "
                    + "Access tokens will not survive a restart.");
        } else {
            if (configuredSecret.getBytes(StandardCharsets.UTF_8).length < 32) {
                log.warn("hamyar.auth.jwt-secret is shorter than 32 bytes; use a longer key.");
            }
            this.secret = configuredSecret.getBytes(StandardCharsets.UTF_8);
        }
    }

    /**
     * Issues one access token for the user.
     *
     * @param user the authenticated account with its role fetched
     * @param now  the issue instant, taken from the injected clock
     * @return the signed JWT
     */
    public String issue(User user, Instant now) {
        long issuedAt = now.getEpochSecond();
        Map<String, Object> claims = new LinkedHashMap<>();
        claims.put("sub", user.getId());
        claims.put("role", user.getRole().getName().name());
        claims.put("iss", ISSUER);
        claims.put("iat", issuedAt);
        claims.put("exp", issuedAt + ACCESS_TOKEN_TTL_SECONDS);

        String header = BASE64_URL.encodeToString(
                "{\"alg\":\"HS256\",\"typ\":\"JWT\"}".getBytes(StandardCharsets.UTF_8));
        String payload = BASE64_URL.encodeToString(
                objectMapper.writeValueAsBytes(claims));
        String signingInput = header + "." + payload;
        return signingInput + "." + BASE64_URL.encodeToString(hmac(signingInput));
    }

    /**
     * Verifies one access token and returns its claims.
     *
     * <p>Returns empty for any malformed, forged, expired or foreign token; the caller turns that
     * into {@code 401 AUTH-002} without leaking which check failed.</p>
     *
     * @param token the compact serialization received in the {@code Authorization} header
     * @param now   the current instant, taken from the injected clock
     */
    public Optional<TokenClaims> verify(String token, Instant now) {
        if (token == null || token.isBlank()) {
            return Optional.empty();
        }
        String[] parts = token.split("\\.");
        if (parts.length != 3) {
            return Optional.empty();
        }
        try {
            JsonNode header = readJson(parts[0]);
            if (!REQUIRED_ALGORITHM.equals(header.path("alg").asString())) {
                return Optional.empty();
            }

            // Constant-time comparison over the raw bytes, never over the encoded strings.
            byte[] expected = hmac(parts[0] + "." + parts[1]);
            byte[] received = BASE64_URL_DECODER.decode(parts[2]);
            if (!MessageDigest.isEqual(expected, received)) {
                return Optional.empty();
            }

            JsonNode claims = readJson(parts[1]);
            if (!ISSUER.equals(claims.path("iss").asString())) {
                return Optional.empty();
            }
            long expiresAt = numericClaim(claims, "exp");
            if (expiresAt <= now.getEpochSecond()) {
                return Optional.empty();
            }
            long issuedAt = numericClaim(claims, "iat");
            if (issuedAt > now.getEpochSecond() + CLOCK_SKEW_SECONDS) {
                return Optional.empty();
            }
            long userId = numericClaim(claims, "sub");
            RoleName role = RoleName.valueOf(claims.path("role").asString());
            return Optional.of(new TokenClaims(userId, role, Instant.ofEpochSecond(expiresAt)));
        } catch (RuntimeException exception) {
            // Malformed base64, JSON, numbers or a role that is not in the enum.
            return Optional.empty();
        }
    }

    private JsonNode readJson(String encoded) {
        JsonNode node = objectMapper.readTree(BASE64_URL_DECODER.decode(encoded));
        if (node == null || !node.isObject()) {
            throw new IllegalArgumentException("a JWT segment must be a JSON object");
        }
        return node;
    }

    /** Numeric claim; a numeric string is tolerated for tokens issued by earlier builds. */
    private static long numericClaim(JsonNode claims, String name) {
        JsonNode value = claims.get(name);
        if (value == null) {
            throw new IllegalArgumentException("missing claim " + name);
        }
        if (value.isNumber()) {
            return value.asLong();
        }
        return Long.parseLong(value.asString());
    }

    /**
     * Claims of a verified access token.
     *
     * <p>A class rather than a record because {@code DtoRulesTest} applies its Request/Response/
     * Params naming rule to every record of the project.</p>
     */
    public static final class TokenClaims {

        private final Long userId;
        private final RoleName role;
        private final Instant expiresAt;

        public TokenClaims(Long userId, RoleName role, Instant expiresAt) {
            this.userId = userId;
            this.role = role;
            this.expiresAt = expiresAt;
        }

        public Long userId() {
            return userId;
        }

        public RoleName role() {
            return role;
        }

        public Instant expiresAt() {
            return expiresAt;
        }
    }

    private byte[] hmac(String signingInput) {
        try {
            Mac mac = Mac.getInstance(HMAC_ALGORITHM);
            mac.init(new SecretKeySpec(secret, HMAC_ALGORITHM));
            return mac.doFinal(signingInput.getBytes(StandardCharsets.UTF_8));
        } catch (GeneralSecurityException exception) {
            throw new IllegalStateException("HmacSHA256 is not available in this JVM", exception);
        }
    }
}
