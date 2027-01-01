package ir.ArkByte.hamyar.payment.gateway;

import java.math.BigDecimal;
import java.util.Map;

import ir.ArkByte.hamyar.common.exception.IntegrationUnavailableException;
import ir.ArkByte.hamyar.payment.domain.Payment;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

/** Fails closed in production until a real provider is configured. */
@Component
@Profile("prod")
@ConditionalOnProperty(name = "hamyar.payment.mock.enabled", havingValue = "false", matchIfMissing = true)
public class UnavailableProductionPaymentGateway implements PaymentGateway {

    @Override
    public PaymentInitResult initiate(Payment payment) {
        throw unavailable();
    }

    @Override
    public PaymentVerifyResult verify(Payment payment, Map<String, String> callbackParams) {
        throw unavailable();
    }

    @Override
    public RefundResult refund(Payment payment, BigDecimal amount, String idempotencyKey) {
        throw unavailable();
    }

    @Override
    public boolean supportsAutomatedRefunds() {
        return false;
    }

    private static IntegrationUnavailableException unavailable() {
        return new IntegrationUnavailableException(
                "A real payment gateway is not configured for the production profile");
    }
}
