package ir.ArkByte.hamyar.notification.domain;

/** Message type recorded in {@code notification_deliveries} (phase 4). */
public enum DeliveryType {
    REMINDER,
    APPOINTMENT_BOOKED,
    APPOINTMENT_RESCHEDULED,
    APPOINTMENT_CANCELLED,
    VERIFICATION,
    TEST
}
