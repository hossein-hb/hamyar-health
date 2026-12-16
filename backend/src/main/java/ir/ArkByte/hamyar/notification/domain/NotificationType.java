package ir.ArkByte.hamyar.notification.domain;

/**
 * Kind of a notification of the product. Every value except {@link #OTP} is also a row of the
 * in-app feed; a one-time code is only ever an e-mail.
 */
public enum NotificationType {
    REMINDER_DUE,
    APPOINTMENT_BOOKED,
    APPOINTMENT_RESCHEDULED,
    APPOINTMENT_CANCELLED,
    APPOINTMENT_COMPLETED,
    DOCTOR_VERIFIED,
    DOCTOR_REJECTED,
    TEST,
    OTP,
    TICKET_UPDATED,
    APPOINTMENT_PAYMENT_EXPIRED
}
