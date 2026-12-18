package ir.ArkByte.hamyar.appointment.config;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Configuration;

/** Registers the prescription document resource-limit settings. */
@Configuration
@EnableConfigurationProperties(PrescriptionDocumentProperties.class)
public class PrescriptionDocumentConfig {
}
