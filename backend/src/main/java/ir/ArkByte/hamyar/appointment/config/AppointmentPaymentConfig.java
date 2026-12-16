package ir.ArkByte.hamyar.appointment.config;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Configuration;

/** Registers {@link AppointmentPaymentProperties} for the booking payment hold. */
@Configuration
@EnableConfigurationProperties(AppointmentPaymentProperties.class)
public class AppointmentPaymentConfig {
}
