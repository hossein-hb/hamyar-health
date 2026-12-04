package ir.ArkByte.hamyar.common.security;

import java.nio.charset.StandardCharsets;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

/**
 * Refuses to start production with a missing or weak signing key (phase 5).
 *
 * <p>The key is supplied through {@code HAMYAR_AUTH_JWT_SECRET}, never a properties file. Production
 * also rejects the local Compose fallback, empty values and keys shorter than the 256 bits HS256
 * expects. A silent ephemeral key in production would invalidate every token on each restart and
 * could hide a misconfigured deployment.</p>
 */
@Component
@Profile("prod")
public class JwtSecretGuard {

    /** HS256 wants at least 256 bits of key material. */
    private static final int MIN_SECRET_BYTES = 32;
        private static final String LOCAL_COMPOSE_SECRET =
            "local-only-change-this-secret-before-deploying-1234";

    public JwtSecretGuard(@Value("${hamyar.auth.jwt-secret:}") String secret) {
        if (secret == null || secret.isBlank() || LOCAL_COMPOSE_SECRET.equals(secret)
            || secret.startsWith("CHANGE_ME")) {
            throw new IllegalStateException(
                "HAMYAR_AUTH_JWT_SECRET must be a production secret in the prod profile");
        }
        if (secret.getBytes(StandardCharsets.UTF_8).length < MIN_SECRET_BYTES) {
            throw new IllegalStateException(
                    "HAMYAR_AUTH_JWT_SECRET must be at least 32 bytes for HS256");
        }
    }
}
