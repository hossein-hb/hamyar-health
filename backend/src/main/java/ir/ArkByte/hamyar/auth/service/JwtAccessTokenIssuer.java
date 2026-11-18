package ir.ArkByte.hamyar.auth.service;

import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Instant;
import java.util.Base64;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import ir.ArkByte.hamyar.user.domain.RoleName;
import ir.ArkByte.hamyar.user.domain.User;

/**
 * Issues the stateless 15-minute access token of API v2.
 *
 * <p>The project has no JWT library in {@code pom.xml} and this task must not add dependencies, so
 * the compact serialization is written here: an HS256 JWS over the minimal claim set
 * {@code sub}, {@code role}, {@code iat}, {@code exp} and {@code iss}. No personal data beyond the
 * user id and the role is embedded, which keeps the token safe to log out of accidental responses
 * (ERD D15).</p>
 *
 * <p>The signing key comes from {@code hamyar.auth.jwt-secret}. When it is absent (development,
 * and every run of the test suite) an ephemeral 256-bit key is generated once per process: tokens
 * then stop working after a restart, which is preferable to shipping a default secret in the
 * repository.</p>
 */
@Component
public class JwtAccessTokenIssuer {

    /** Access-token lifetime documented by API v2 (15 minutes). */
    public static final int ACCESS_TOKEN_TTL_SECONDS = 900;

    private static final String HMAC_ALGORITHM = "HmacSHA256";
    private static final String HEADER = "{\"alg\":\"HS256\",\"typ\":\"JWT\"}";
    private static final String ISSUER = "hamyar";

    private static final Logger log = LoggerFactory.getLogger(JwtAccessTokenIssuer.class);
    private static final Base64.Encoder BASE64_URL = Base64.getUrlEncoder().withoutPadding();

    private final byte[] secret;

    public JwtAccessTokenIssuer(@Value("${hamyar.auth.jwt-secret:}") String configuredSecret) {
        if (configuredSecret == null || configuredSecret.isBlank()) {
            byte[] generated = new byte[32];
            new SecureRandom().nextBytes(generated);
            this.secret = generated;
            log.warn("hamyar.auth.jwt-secret is not set; using an ephemeral signing key. "
                    + "Access tokens will not survive a restart.");
        } else {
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
        String payload = "{\"sub\":\"" + user.getId()
                + "\",\"role\":\"" + user.getRole().getName()
                + "\",\"iss\":\"" + ISSUER
                + "\",\"iat\":" + issuedAt
                + ",\"exp\":" + (issuedAt + ACCESS_TOKEN_TTL_SECONDS) + "}";
        String signingInput = encode(HEADER) + "." + encode(payload);
        return signingInput + "." + sign(signingInput);
    }

    private static String encode(String value) {
        return BASE64_URL.encodeToString(value.getBytes(StandardCharsets.UTF_8));
    }

    /**
     * Verifies one access token and returns its claims.
     *
     * <p>Checks the signature, the issuer and the expiry, so the HTTP filter can trust the result
     * without any database round trip. Returns empty for any malformed, forged or expired token.</p>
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
        byte[] expectedSignature = sign(parts[0] + "." + parts[1]).getBytes(StandardCharsets.UTF_8);
        if (!MessageDigest.isEqual(expectedSignature, parts[2].getBytes(StandardCharsets.UTF_8))) {
            return Optional.empty();
        }
        try {
            String payload = new String(Base64.getUrlDecoder().decode(parts[1]),
                    StandardCharsets.UTF_8);
            if (!payload.contains("\"iss\":\"" + ISSUER + "\"")) {
                return Optional.empty();
            }
            long expiresAt = longClaim(payload, "exp");
            if (expiresAt <= now.getEpochSecond()) {
                return Optional.empty();
            }
            long userId = longClaim(payload, "sub");
            RoleName role = RoleName.valueOf(stringClaim(payload, "role"));
            return Optional.of(new TokenClaims(userId, role, Instant.ofEpochSecond(expiresAt)));
        } catch (IllegalArgumentException exception) {
            return Optional.empty();
        }
    }

    private static String stringClaim(String payload, String name) {
        Matcher matcher = Pattern.compile("\"" + name + "\":\"([^\"]*)\"").matcher(payload);
        if (!matcher.find()) {
            throw new IllegalArgumentException("missing claim " + name);
        }
        return matcher.group(1);
    }

    private static long longClaim(String payload, String name) {
        Matcher matcher = Pattern.compile("\"" + name + "\":(\\d+)").matcher(payload);
        if (!matcher.find()) {
            throw new IllegalArgumentException("missing claim " + name);
        }
        return Long.parseLong(matcher.group(1));
    }

    /** Claims of a verified access token. */
    public record TokenClaims(Long userId, RoleName role, Instant expiresAt) {
    }

    private String sign(String signingInput) {
        try {
            Mac mac = Mac.getInstance(HMAC_ALGORITHM);
            mac.init(new SecretKeySpec(secret, HMAC_ALGORITHM));
            return BASE64_URL.encodeToString(mac.doFinal(signingInput.getBytes(StandardCharsets.UTF_8)));
        } catch (GeneralSecurityException exception) {
            throw new IllegalStateException("HmacSHA256 is not available in this JVM", exception);
        }
    }
}
