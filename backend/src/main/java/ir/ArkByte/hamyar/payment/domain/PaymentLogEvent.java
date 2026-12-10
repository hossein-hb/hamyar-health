package ir.ArkByte.hamyar.payment.domain;

/** Auditable events in the payment lifecycle. */
public enum PaymentLogEvent {
    INITIATED,
    CALLBACK_RECEIVED,
    VERIFIED,
    APPROVED,
    REJECTED,
    CANCELED,
    EXPIRED
}
