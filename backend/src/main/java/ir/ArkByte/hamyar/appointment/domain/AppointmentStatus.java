package ir.ArkByte.hamyar.appointment.domain;

/**
 * Lifecycle state of an appointment; PENDING is reserved for a future approval flow.
 */
public enum AppointmentStatus {
    PENDING,
    CONFIRMED,
    CANCELLED,
    COMPLETED,
    PENDING_PAYMENT,
    EXPIRED
}
