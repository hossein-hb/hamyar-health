package ir.ArkByte.hamyar.appointment.domain;

/**
 * Lifecycle state of a voice or text booking proposal.
 */
public enum BookingProposalStatus {
    DRAFT,
    CONFIRMED,
    REJECTED,
    EXPIRED
}
