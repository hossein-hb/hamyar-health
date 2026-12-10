package ir.ArkByte.hamyar.video.config;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Configuration;

/**
 * Registers {@link JaasProperties} with the application context.
 *
 * <p>A separate configuration class keeps the prefix next to its properties, the same way
 * {@code MailConfig} binds the SMTP settings.</p>
 */
@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(JaasProperties.class)
public class JaasConfig {
}
