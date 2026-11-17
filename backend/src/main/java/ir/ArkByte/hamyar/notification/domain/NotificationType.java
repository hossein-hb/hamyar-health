package ir.ArkByte.hamyar.notification.domain;

/**
 * Kind of an in-app notification.
 */
public enum NotificationType {
    REMINDER_DUE,
    APPOINTMENT_BOOKED,
    APPOINTMENT_RESCHEDULED,
    APPOINTMENT_CANCELLED,
    APPOINTMENT_COMPLETED,
    FAMILY_NOTIFICATION_SENT,
    DOCTOR_VERIFIED,
    DOCTOR_REJECTED,
    TEST
}
