package ir.ArkByte.hamyar.video.config;

import java.nio.charset.StandardCharsets;
import java.util.regex.Pattern;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Self-hosted Jitsi settings of the video visits; prefix {@code hamyar.jitsi}.
 *
 * <p>The integration is disabled by default. Turning it on requires a hostname-only domain, a
 * non-blank App ID, an HMAC secret of at least 32 UTF-8 bytes and a valid token lifetime. The
 * secret is used as raw UTF-8 text, matching the value configured on the Jitsi side; it is never
 * logged, returned or included in an exception message. Validation runs when the issuer is built
 * while enabled, so a disabled configuration never needs these values.</p>
 */
@ConfigurationProperties(prefix = "hamyar.jitsi")
public class SelfHostedJitsiProperties {

    /** HS256 needs at least 256 bits of key material. */
    public static final int MIN_SECRET_BYTES = 32;

    /** Bounds of the token lifetime in seconds. */
    public static final long MIN_TTL_SECONDS = 60;
    public static final long MAX_TTL_SECONDS = 86_400;

    /** A hostname only: labels of letters, digits and inner hyphens, separated by dots. */
    private static final Pattern HOSTNAME = Pattern.compile(
            "^(?=.{1,253}$)(?:[A-Za-z0-9](?:[A-Za-z0-9-]{0,61}[A-Za-z0-9])?)"
                    + "(?:\\.(?:[A-Za-z0-9](?:[A-Za-z0-9-]{0,61}[A-Za-z0-9])?))*$");

    /** Turns self-hosted Jitsi token signing on; disabled by default. */
    private boolean enabled;

    /** Public host of the Jitsi deployment, without scheme, path or trailing slash. */
    private String domain = "";

    /** Jitsi App ID, also the {@code iss} claim of every token. */
    private String appId = "";

    /** Shared HMAC secret as raw UTF-8 text; never logged or returned. */
    private String appSecret = "";

    /** Lifetime of one signed token in seconds; capped at 10 minutes after the visit ends. */
    private long tokenTtlSeconds = 3600;

    public boolean isEnabled() {
        return enabled;
    }

    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
    }

    public String getDomain() {
        return domain;
    }

    public void setDomain(String domain) {
        this.domain = domain == null ? "" : domain.trim();
    }

    public String getAppId() {
        return appId;
    }

    public void setAppId(String appId) {
        this.appId = appId == null ? "" : appId.trim();
    }

    public String getAppSecret() {
        return appSecret;
    }

    public void setAppSecret(String appSecret) {
        this.appSecret = appSecret == null ? "" : appSecret;
    }

    public long getTokenTtlSeconds() {
        return tokenTtlSeconds;
    }

    public void setTokenTtlSeconds(long tokenTtlSeconds) {
        this.tokenTtlSeconds = tokenTtlSeconds;
    }

    /**
     * Validates the configuration when the integration is enabled; a disabled configuration is
     * always valid. Error messages name the environment variable and never include the secret.
     */
    public void validate() {
        if (!enabled) {
            return;
        }
        if (domain == null || domain.isBlank() || !HOSTNAME.matcher(domain).matches()) {
            throw new IllegalStateException("HAMYAR_JITSI_DOMAIN must be a hostname only "
                    + "(no scheme, path, port or trailing slash) when HAMYAR_JITSI_ENABLED=true");
        }
        if (appId == null || appId.isBlank()) {
            throw new IllegalStateException("HAMYAR_JITSI_APP_ID must be set when "
                    + "HAMYAR_JITSI_ENABLED=true");
        }
        if (appSecret == null || appSecret.isBlank()) {
            throw new IllegalStateException("HAMYAR_JITSI_APP_SECRET must be set when "
                    + "HAMYAR_JITSI_ENABLED=true");
        }
        if (appSecret.getBytes(StandardCharsets.UTF_8).length < MIN_SECRET_BYTES) {
            throw new IllegalStateException("HAMYAR_JITSI_APP_SECRET must be at least "
                    + MIN_SECRET_BYTES + " UTF-8 bytes for HS256");
        }
        if (tokenTtlSeconds < MIN_TTL_SECONDS || tokenTtlSeconds > MAX_TTL_SECONDS) {
            throw new IllegalStateException("HAMYAR_JITSI_TOKEN_TTL must be between "
                    + MIN_TTL_SECONDS + " and " + MAX_TTL_SECONDS + " when "
                    + "HAMYAR_JITSI_ENABLED=true");
        }
    }

    @Override
    public String toString() {
        return "SelfHostedJitsiProperties{enabled=" + enabled + ", domain='" + domain
                + "', appId='" + appId + "', tokenTtlSeconds=" + tokenTtlSeconds
                + ", appSecret=***}";
    }
}
