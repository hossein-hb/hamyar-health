package ir.ArkByte.hamyar.appointment.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.boot.context.properties.bind.Bindable;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.boot.context.properties.source.MapConfigurationPropertySource;

class MedicalDocumentPropertiesTest {

    @Test
    void defaultsToTenDocumentsPerAppointment() {
        MedicalDocumentProperties properties = new MedicalDocumentProperties();

        assertEquals(10, properties.getMaxPerAppointment());
        assertEquals(10, MedicalDocumentProperties.DEFAULT_MAX_PER_APPOINTMENT);
    }

    @Test
    void quotaCanBeOverriddenWithinTheAllowedRange() {
        Map<String, String> values = Map.of(
                "hamyar.documents.max-per-appointment", "25");
        MedicalDocumentProperties bound = new Binder(new MapConfigurationPropertySource(values))
                .bind("hamyar.documents", Bindable.of(MedicalDocumentProperties.class))
                .get();

        assertEquals(25, bound.getMaxPerAppointment());

        MedicalDocumentProperties properties = new MedicalDocumentProperties();
        properties.setMaxPerAppointment(MedicalDocumentProperties.MAX_PER_APPOINTMENT_LIMIT);
        assertEquals(MedicalDocumentProperties.MAX_PER_APPOINTMENT_LIMIT,
                properties.getMaxPerAppointment());
    }

    @Test
    void zeroAndNegativeQuotasAreRejected() {
        MedicalDocumentProperties properties = new MedicalDocumentProperties();

        assertThrows(IllegalArgumentException.class, () -> properties.setMaxPerAppointment(0));
        assertThrows(IllegalArgumentException.class, () -> properties.setMaxPerAppointment(-1));

        Map<String, String> values = Map.of(
                "hamyar.documents.max-per-appointment", "0");
        assertThrows(RuntimeException.class, () -> new Binder(new MapConfigurationPropertySource(values))
                .bind("hamyar.documents", Bindable.of(MedicalDocumentProperties.class))
                .get());
    }

    @Test
    void quotaAboveTheMaximumIsRejected() {
        MedicalDocumentProperties properties = new MedicalDocumentProperties();

        assertThrows(IllegalArgumentException.class, () -> properties.setMaxPerAppointment(
                MedicalDocumentProperties.MAX_PER_APPOINTMENT_LIMIT + 1));

        Map<String, String> values = Map.of(
                "hamyar.documents.max-per-appointment",
                Integer.toString(MedicalDocumentProperties.MAX_PER_APPOINTMENT_LIMIT + 1));
        assertThrows(RuntimeException.class, () -> new Binder(new MapConfigurationPropertySource(values))
                .bind("hamyar.documents", Bindable.of(MedicalDocumentProperties.class))
                .get());
    }
}
