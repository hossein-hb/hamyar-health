package ir.ArkByte.hamyar.payment.api.dto;

import java.math.BigDecimal;
import java.time.Instant;

import ir.ArkByte.hamyar.payment.domain.PaymentStatus;
import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "Payment details. Monetary amounts are Toman (IRT).")
public record PaymentResponse(
        Long id,
        Long userId,
        @Schema(description = "Payment amount in Toman (IRT).", example = "50000.00")
        BigDecimal amount,
        String currency,
        PaymentStatus status,
        String gateway,
        String gatewayReference,
        String description,
        Instant createdAt,
        Instant updatedAt,
        Instant paidAt,
        Long approvedByUserId,
        String rejectionReason) {
}
