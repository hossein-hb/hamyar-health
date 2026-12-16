package ir.ArkByte.hamyar.doctor.config;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Configuration;

/** Registers {@link PricingProperties} for the doctor pricing rules. */
@Configuration
@EnableConfigurationProperties(PricingProperties.class)
public class PricingConfig {
}
