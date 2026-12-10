package ir.ArkByte.hamyar.payment.api.dto;

import java.math.BigDecimal;

import ir.ArkByte.hamyar.payment.domain.PaymentStatus;
import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "Initiated payment and simulated gateway destination; amount is in Toman (IRT).")
public record PaymentInitiateResponse(
        Long paymentId,
        PaymentStatus status,
        @Schema(description = "Payment amount in Toman (IRT).", example = "50000.00")
        BigDecimal amount,
        String currency,
        String gatewayUrl) {
}
