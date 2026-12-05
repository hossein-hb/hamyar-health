package ir.ArkByte.hamyar.reminder.domain;

/**
 * Category of a reminder. The product knows exactly two kinds:
 *
 * <ul>
 *   <li>{@link #APPOINTMENT} - a reminder tied to a doctor appointment;</li>
 *   <li>{@link #PREPARATION} - what the patient must do before a visit or a test (fasting,
 *       documents, pausing or taking medication, ...).</li>
 * </ul>
 *
 * <p>There is deliberately no medication, daily or general category: a reminder always serves a
 * medical appointment.</p>
 */
public enum ReminderType {
    APPOINTMENT,
    PREPARATION
}
