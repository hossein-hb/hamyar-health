package ir.ArkByte.hamyar.notification.domain;

/**
 * Kind of entity an in-app notification points at; resolved by the application, no foreign key.
 */
public enum NotificationEntityType {
    REMINDER,
    APPOINTMENT,
    DOCTOR,
    TICKET
}
