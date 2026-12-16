package ir.ArkByte.hamyar.appointment.config;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Configuration;

/** Registers the booking payment-hold and payment-expiry settings. */
@Configuration
@EnableConfigurationProperties({AppointmentPaymentProperties.class, AppointmentPaymentExpiryProperties.class})
public class AppointmentPaymentConfig {
}
