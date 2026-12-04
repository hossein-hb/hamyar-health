package ir.ArkByte.hamyar.reminder.domain;

/**
 * Lifecycle state of an appointment reminder.
 *
 * <p>{@link #CANCELLED} belongs to the system: the appointment was cancelled or the reminder's time
 * passed before it could be delivered. {@link #DISMISSED} records that the user switched the
 * notification off, so only an explicit user action brings the reminder back.</p>
 */
public enum ReminderStatus {
    CONFIRMED,
    COMPLETED,
    CANCELLED,
    DISMISSED
}
