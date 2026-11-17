package ir.ArkByte.hamyar.notification.domain;

/**
 * Outcome of one outbound notification delivery.
 */
public enum DeliveryStatus {
    PENDING,
    SENT,
    FAILED,
    SKIPPED
}
