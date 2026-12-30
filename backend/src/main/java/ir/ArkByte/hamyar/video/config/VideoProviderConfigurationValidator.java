package ir.ArkByte.hamyar.video.config;

import org.springframework.stereotype.Component;

/**
 * Keeps the meeting providers exclusive at startup (decision D1).
 *
 * <p>Hamyar Health runs either JaaS or Self-hosted Jitsi, never both. The two properties beans are
 * injected into the constructor, so both are bound before this check runs and the result does not
 * depend on bean initialization order. Provider-specific validation stays in
 * {@code JaasTokenIssuer} and {@code SelfHostedJitsiTokenIssuer}; this guard only rejects the
 * combination where both are enabled. The error names the two environment variables and never
 * includes a credential.</p>
 */
@Component
public class VideoProviderConfigurationValidator {

    public VideoProviderConfigurationValidator(JaasProperties jaasProperties,
                                               SelfHostedJitsiProperties selfHostedJitsiProperties) {
        if (jaasProperties.isEnabled() && selfHostedJitsiProperties.isEnabled()) {
            throw new IllegalStateException("JAAS_ENABLED and HAMYAR_JITSI_ENABLED cannot both be "
                    + "true; enable only one video provider");
        }
    }
}
