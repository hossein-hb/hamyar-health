package ir.ArkByte.hamyar.payment.gateway;

/** Result returned only after the provider has confirmed (or rejected) a refund operation. */
public record RefundResult(boolean confirmed, String reference, String failureCode,
                           String message, boolean simulated) {
}
