package ir.ArkByte.hamyar.reminder.domain;

/**
 * Category of a reminder.
 *
 * <p>A reminder always belongs to a doctor appointment, so {@link #APPOINTMENT} is the only value.
 * There is no {@code PREPARATION} kind: neither the appointment nor the doctor profile carries a
 * prerequisite (fasting, documents, medication) that the automatic flow could schedule.</p>
 */
public enum ReminderType {
    APPOINTMENT
}
