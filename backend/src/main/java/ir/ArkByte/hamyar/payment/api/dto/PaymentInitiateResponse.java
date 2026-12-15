package ir.ArkByte.hamyar.payment.api.dto;

import java.math.BigDecimal;

import ir.ArkByte.hamyar.payment.domain.PaymentStatus;
import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "Initiated payment and simulated gateway destination; amount is in Toman (IRT).")
public record PaymentInitiateResponse(
        @Schema(description = "Created payment id.", example = "501") Long paymentId,
        @Schema(description = "Initial payment state; normally PENDING until callback verification.", example = "PENDING") PaymentStatus status,
        @Schema(description = "Payment amount in Toman (IRT).", example = "50000.00")
        BigDecimal amount,
        @Schema(description = "Currency code.", example = "IRT") String currency,
        @Schema(description = "Simulated Mock Gateway redirect/callback URL. Follow the returned URL; do not collect card, CVV, OTP, or banking data in Hamyar.") String gatewayUrl) {
}
