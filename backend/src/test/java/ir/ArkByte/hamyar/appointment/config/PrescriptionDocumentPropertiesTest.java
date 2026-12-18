package ir.ArkByte.hamyar.appointment.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.boot.context.properties.bind.Bindable;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.boot.context.properties.source.MapConfigurationPropertySource;

class PrescriptionDocumentPropertiesTest {

    @Test
    void defaultsToTenPrescriptionDocumentsPerAppointment() {
        PrescriptionDocumentProperties properties = new PrescriptionDocumentProperties();

        assertEquals(10, properties.getMaxPerAppointment());
        assertEquals(10, PrescriptionDocumentProperties.DEFAULT_MAX_PER_APPOINTMENT);
    }

    @Test
    void quotaCanBeOverriddenWithinTheAllowedRange() {
        Map<String, String> values = Map.of(
                "hamyar.prescription-documents.max-per-appointment", "25");
        PrescriptionDocumentProperties bound = new Binder(new MapConfigurationPropertySource(values))
                .bind("hamyar.prescription-documents",
                        Bindable.of(PrescriptionDocumentProperties.class))
                .get();

        assertEquals(25, bound.getMaxPerAppointment());

        PrescriptionDocumentProperties properties = new PrescriptionDocumentProperties();
        properties.setMaxPerAppointment(PrescriptionDocumentProperties.MAX_PER_APPOINTMENT_LIMIT);
        assertEquals(PrescriptionDocumentProperties.MAX_PER_APPOINTMENT_LIMIT,
                properties.getMaxPerAppointment());
    }

    @Test
    void zeroAndNegativeQuotasAreRejected() {
        PrescriptionDocumentProperties properties = new PrescriptionDocumentProperties();

        assertThrows(IllegalArgumentException.class, () -> properties.setMaxPerAppointment(0));
        assertThrows(IllegalArgumentException.class, () -> properties.setMaxPerAppointment(-1));

        Map<String, String> values = Map.of(
                "hamyar.prescription-documents.max-per-appointment", "0");
        assertThrows(RuntimeException.class, () -> new Binder(new MapConfigurationPropertySource(values))
                .bind("hamyar.prescription-documents",
                        Bindable.of(PrescriptionDocumentProperties.class))
                .get());
    }

    @Test
    void quotaAboveTheMaximumIsRejected() {
        PrescriptionDocumentProperties properties = new PrescriptionDocumentProperties();

        assertThrows(IllegalArgumentException.class, () -> properties.setMaxPerAppointment(
                PrescriptionDocumentProperties.MAX_PER_APPOINTMENT_LIMIT + 1));

        Map<String, String> values = Map.of(
                "hamyar.prescription-documents.max-per-appointment",
                Integer.toString(PrescriptionDocumentProperties.MAX_PER_APPOINTMENT_LIMIT + 1));
        assertThrows(RuntimeException.class, () -> new Binder(new MapConfigurationPropertySource(values))
                .bind("hamyar.prescription-documents",
                        Bindable.of(PrescriptionDocumentProperties.class))
                .get());
    }
}
