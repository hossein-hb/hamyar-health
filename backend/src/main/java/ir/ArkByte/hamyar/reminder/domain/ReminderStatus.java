package ir.ArkByte.hamyar.reminder.domain;

/**
 * Lifecycle state of a reminder; drafts and rejected reminders are AI drafts.
 */
public enum ReminderStatus {
    DRAFT,
    CONFIRMED,
    COMPLETED,
    CANCELLED,
    REJECTED
}
