package ir.ArkByte.hamyar.appointment.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.time.Duration;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.boot.context.properties.bind.Bindable;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.boot.context.properties.source.MapConfigurationPropertySource;

class AppointmentPaymentPropertiesTest {

    @Test
    void defaultsToFifteenMinutes() {
        AppointmentPaymentProperties properties = new AppointmentPaymentProperties();

        assertEquals(15, properties.getPaymentTimeoutMinutes());
        assertEquals(Duration.ofMinutes(15), properties.paymentTimeout());
    }

    @Test
    void timeoutCanBeOverridden() {
        Map<String, String> values = Map.of(
                "hamyar.appointment.payment-timeout-minutes", "30");
        AppointmentPaymentProperties bound = new Binder(new MapConfigurationPropertySource(values))
                .bind("hamyar.appointment", Bindable.of(AppointmentPaymentProperties.class))
                .get();

        assertEquals(30, bound.getPaymentTimeoutMinutes());
        assertEquals(Duration.ofMinutes(30), bound.paymentTimeout());
    }

    @Test
    void zeroAndNegativeTimeoutsAreRejected() {
        AppointmentPaymentProperties properties = new AppointmentPaymentProperties();

        assertThrows(IllegalArgumentException.class, () -> properties.setPaymentTimeoutMinutes(0));
        assertThrows(IllegalArgumentException.class, () -> properties.setPaymentTimeoutMinutes(-1));

        Map<String, String> values = Map.of(
                "hamyar.appointment.payment-timeout-minutes", "0");
        assertThrows(RuntimeException.class, () -> new Binder(new MapConfigurationPropertySource(values))
                .bind("hamyar.appointment", Bindable.of(AppointmentPaymentProperties.class))
                .get());
    }
}
