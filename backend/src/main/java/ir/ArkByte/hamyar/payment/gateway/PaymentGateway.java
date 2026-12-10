package ir.ArkByte.hamyar.payment.gateway;

import java.util.Map;

import ir.ArkByte.hamyar.payment.domain.Payment;

/** Gateway boundary; payment lifecycle and wallet accounting remain in PaymentService. */
public interface PaymentGateway {

    PaymentInitResult initiate(Payment payment);

    PaymentVerifyResult verify(Payment payment, Map<String, String> callbackParams);

    void refund(Payment payment);

    default String gatewayName() {
        return "UNCONFIGURED";
    }
}
