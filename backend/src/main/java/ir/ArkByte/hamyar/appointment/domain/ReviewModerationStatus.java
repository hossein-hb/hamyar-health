package ir.ArkByte.hamyar.appointment.domain;

/** Moderation state of a doctor review (ERD D18, admin review queue). */
public enum ReviewModerationStatus {
    PENDING,
    APPROVED,
    REJECTED
}
