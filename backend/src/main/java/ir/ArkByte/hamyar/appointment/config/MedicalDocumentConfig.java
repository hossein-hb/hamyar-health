package ir.ArkByte.hamyar.appointment.config;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Configuration;

/** Registers the medical document resource-limit settings. */
@Configuration
@EnableConfigurationProperties(MedicalDocumentProperties.class)
public class MedicalDocumentConfig {
}
