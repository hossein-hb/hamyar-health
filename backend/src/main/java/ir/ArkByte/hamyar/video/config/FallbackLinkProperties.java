package ir.ArkByte.hamyar.video.config;

import java.time.Duration;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Shared fallback link settings; prefix {@code hamyar.fallback-link}.
 *
 * <p>The fallback link of a visit expires {@code expirationMargin} after the appointment ends.
 * The margin is independent of the JaaS token settings and of the session join window. It must
 * be positive; an invalid value fails startup.</p>
 */
@ConfigurationProperties(prefix = "hamyar.fallback-link")
public class FallbackLinkProperties {

    /** Default expiration margin after the appointment end: 10 minutes. */
    public static final Duration DEFAULT_EXPIRATION_MARGIN = Duration.ofMinutes(10);

    private Duration expirationMargin = DEFAULT_EXPIRATION_MARGIN;

    public Duration getExpirationMargin() {
        return expirationMargin;
    }

    public void setExpirationMargin(Duration expirationMargin) {
        if (expirationMargin == null || expirationMargin.isZero() || expirationMargin.isNegative()) {
            throw new IllegalArgumentException(
                    "hamyar.fallback-link.expiration-margin must be a positive duration");
        }
        this.expirationMargin = expirationMargin;
    }
}
