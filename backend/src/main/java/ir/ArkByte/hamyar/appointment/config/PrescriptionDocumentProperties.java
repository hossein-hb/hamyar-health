package ir.ArkByte.hamyar.appointment.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Resource limits for prescription documents; prefix {@code hamyar.prescription-documents}.
 *
 * <p>The per-appointment upload quota bounds storage use and limits the size of the metadata
 * list. The value must be between 1 and {@value #MAX_PER_APPOINTMENT_LIMIT}; an invalid value
 * fails startup.</p>
 */
@ConfigurationProperties(prefix = "hamyar.prescription-documents")
public class PrescriptionDocumentProperties {

    public static final int DEFAULT_MAX_PER_APPOINTMENT = 10;
    public static final int MAX_PER_APPOINTMENT_LIMIT = 100;

    private int maxPerAppointment = DEFAULT_MAX_PER_APPOINTMENT;

    public int getMaxPerAppointment() {
        return maxPerAppointment;
    }

    public void setMaxPerAppointment(int maxPerAppointment) {
        if (maxPerAppointment <= 0) {
            throw new IllegalArgumentException(
                    "hamyar.prescription-documents.max-per-appointment must be positive");
        }
        if (maxPerAppointment > MAX_PER_APPOINTMENT_LIMIT) {
            throw new IllegalArgumentException(
                    "hamyar.prescription-documents.max-per-appointment must not exceed "
                            + MAX_PER_APPOINTMENT_LIMIT);
        }
        this.maxPerAppointment = maxPerAppointment;
    }
}
