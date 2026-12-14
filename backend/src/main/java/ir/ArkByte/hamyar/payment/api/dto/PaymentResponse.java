package ir.ArkByte.hamyar.payment.api.dto;

import java.math.BigDecimal;
import java.time.Instant;

import ir.ArkByte.hamyar.payment.domain.PaymentStatus;
import ir.ArkByte.hamyar.payment.domain.PaymentPurpose;
import ir.ArkByte.hamyar.payment.domain.PaymentFundingSource;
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
        String rejectionReason,
        @Schema(description = "Separates ordinary wallet funding from appointment collections.")
        PaymentPurpose purpose,
        PaymentFundingSource fundingSource,
        Long appointmentId,
        Long doctorId,
        @Schema(description = "Immutable doctor allocation snapshot in Toman (IRT); null for wallet top-ups.", example = "450000.00")
        BigDecimal doctorAllocationAmount,
        @Schema(description = "Immutable Hamyar commission snapshot in Toman (IRT); null for wallet top-ups.", example = "50000.00")
        BigDecimal hamyarCommissionAmount,
        @Schema(description = "Commission rate percentage captured for this payment; null for wallet top-ups.", example = "10.00")
        BigDecimal commissionRate) {
}
