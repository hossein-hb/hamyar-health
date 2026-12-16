package ir.ArkByte.hamyar.appointment.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;

import java.util.Map;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.boot.context.properties.bind.Bindable;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.boot.context.properties.source.MapConfigurationPropertySource;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;

import ir.ArkByte.hamyar.appointment.service.AppointmentPaymentExpiryScheduler;
import ir.ArkByte.hamyar.appointment.service.AppointmentPaymentExpiryService;

class AppointmentPaymentExpiryPropertiesTest {

    @Test
    @DisplayName("defaults enable the scheduler with a 30s scan and batch of 50")
    void defaults() {
        AppointmentPaymentExpiryProperties properties = new AppointmentPaymentExpiryProperties();

        assertTrue(properties.isEnabled());
        assertEquals(30_000L, properties.getScanIntervalMs());
        assertEquals(50, properties.getBatchSize());
    }

    @Test
    @DisplayName("properties can be overridden and enabled=false is accepted")
    void overridesAndDisabled() {
        Map<String, String> values = Map.of(
                "hamyar.appointment.payment-expiry.enabled", "false",
                "hamyar.appointment.payment-expiry.scan-interval-ms", "5000",
                "hamyar.appointment.payment-expiry.batch-size", "10");
        AppointmentPaymentExpiryProperties bound = new Binder(new MapConfigurationPropertySource(values))
                .bind("hamyar.appointment.payment-expiry",
                        Bindable.of(AppointmentPaymentExpiryProperties.class))
                .get();

        assertFalse(bound.isEnabled());
        assertEquals(5_000L, bound.getScanIntervalMs());
        assertEquals(10, bound.getBatchSize());
    }

    @Test
    @DisplayName("non-positive scan interval and batch size fail binding")
    void invalidValuesRejected() {
        AppointmentPaymentExpiryProperties properties = new AppointmentPaymentExpiryProperties();
        assertThrows(IllegalArgumentException.class, () -> properties.setScanIntervalMs(0));
        assertThrows(IllegalArgumentException.class, () -> properties.setScanIntervalMs(-1));
        assertThrows(IllegalArgumentException.class, () -> properties.setBatchSize(0));
        assertThrows(IllegalArgumentException.class, () -> properties.setBatchSize(-1));

        assertThrows(RuntimeException.class, () -> new Binder(new MapConfigurationPropertySource(
                Map.of("hamyar.appointment.payment-expiry.scan-interval-ms", "0")))
                .bind("hamyar.appointment.payment-expiry",
                        Bindable.of(AppointmentPaymentExpiryProperties.class))
                .get());
        assertThrows(RuntimeException.class, () -> new Binder(new MapConfigurationPropertySource(
                Map.of("hamyar.appointment.payment-expiry.batch-size", "-5")))
                .bind("hamyar.appointment.payment-expiry",
                        Bindable.of(AppointmentPaymentExpiryProperties.class))
                .get());
    }

    private final ApplicationContextRunner contextRunner = new ApplicationContextRunner()
            .withUserConfiguration(SchedulerContext.class);

    @Test
    @DisplayName("enabled=false removes the scheduler component completely")
    void disabledSchedulerBeanIsAbsent() {
        contextRunner.withPropertyValues("hamyar.appointment.payment-expiry.enabled=false")
                .run(context -> assertThat(context)
                        .doesNotHaveBean(AppointmentPaymentExpiryScheduler.class));
    }

    @Test
    @DisplayName("the scheduler component exists by default")
    void schedulerBeanExistsByDefault() {
        contextRunner.run(context -> assertThat(context)
                .hasSingleBean(AppointmentPaymentExpiryScheduler.class));
    }

    @Configuration(proxyBeanMethods = false)
    @Import(AppointmentPaymentExpiryScheduler.class)
    static class SchedulerContext {
        @Bean
        AppointmentPaymentExpiryService expiryService() {
            return mock(AppointmentPaymentExpiryService.class);
        }
    }
}
