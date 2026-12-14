package ir.ArkByte.hamyar.payment.domain;

/** Lifecycle states of a payment denominated in Toman (IRT). */
public enum PaymentStatus {
    PENDING,
    APPROVED,
    REJECTED,
    CANCELED,
    EXPIRED,
    PARTIALLY_REFUNDED,
    REFUNDED
}
