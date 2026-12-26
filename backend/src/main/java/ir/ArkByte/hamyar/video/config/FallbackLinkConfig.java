package ir.ArkByte.hamyar.video.config;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Configuration;

/**
 * Registers {@link FallbackLinkProperties} with the application context.
 *
 * <p>A separate configuration class keeps the prefix next to its properties, the same way
 * {@code JaasConfig} binds the JaaS settings.</p>
 */
@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(FallbackLinkProperties.class)
public class FallbackLinkConfig {
}
