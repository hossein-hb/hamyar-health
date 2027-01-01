package ir.ArkByte.hamyar.payment.gateway;

import java.math.BigDecimal;
import java.util.Map;

import ir.ArkByte.hamyar.payment.domain.Payment;

/** Gateway boundary; payment lifecycle and wallet accounting remain in PaymentService. */
public interface PaymentGateway {

    PaymentInitResult initiate(Payment payment);

    PaymentVerifyResult verify(Payment payment, Map<String, String> callbackParams);

    /**
     * Requests a refund and returns its explicit provider outcome. Implementations must treat the
     * idempotency key consistently; accepting a request is not confirmation of a completed refund.
     */
    RefundResult refund(Payment payment, BigDecimal amount, String idempotencyKey);

    /**
     * Whether this provider can execute an automatic refund. False means the workflow must use
     * MANUAL_PROCESSING instead of pretending that an automatic refund succeeded.
     */
    default boolean supportsAutomatedRefunds() {
        return false;
    }

    default String gatewayName() {
        return "UNCONFIGURED";
    }
}
