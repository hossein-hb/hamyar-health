package ir.ArkByte.hamyar.payment.domain;

/** Lifecycle of an explicit patient refund request reviewed and executed by support/admin. */
public enum RefundRequestStatus {
    PENDING_REVIEW,
    APPROVED,
    PROCESSING,
    SUCCEEDED,
    FAILED,
    EXHAUSTED,
    MANUAL_PROCESSING,
    REJECTED
}
