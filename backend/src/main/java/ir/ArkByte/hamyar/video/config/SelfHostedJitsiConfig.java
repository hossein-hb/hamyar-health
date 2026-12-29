package ir.ArkByte.hamyar.video.config;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Configuration;

/**
 * Registers {@link SelfHostedJitsiProperties} with the application context.
 *
 * <p>The issuer bean stays registered while signing is disabled internally, the same way
 * {@code JaasTokenIssuer} works.</p>
 */
@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(SelfHostedJitsiProperties.class)
public class SelfHostedJitsiConfig {
}
