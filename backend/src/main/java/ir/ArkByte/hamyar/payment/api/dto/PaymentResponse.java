package ir.ArkByte.hamyar.payment.api.dto;

import java.math.BigDecimal;
import java.time.Instant;

import ir.ArkByte.hamyar.appointment.domain.AppointmentStatus;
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
        @Schema(description = "Current payment lifecycle state.", example = "PENDING") PaymentStatus status,
        @Schema(description = "Gateway implementation identifier; the current gateway is simulated.", example = "MOCK") String gateway,
        @Schema(description = "Gateway reference, nullable until available.") String gatewayReference,
        String description,
        @Schema(description = "Creation time in ISO-8601 UTC.", example = "2026-12-15T10:00:00Z", format = "date-time") Instant createdAt,
        @Schema(description = "Last update time in ISO-8601 UTC.", example = "2026-12-15T10:00:00Z", format = "date-time") Instant updatedAt,
        @Schema(description = "Successful capture time in ISO-8601 UTC; nullable before capture.", example = "2026-12-15T10:01:00Z", format = "date-time") Instant paidAt,
        Long approvedByUserId,
        String rejectionReason,
        @Schema(description = "Separates ordinary wallet funding from appointment collections.")
        PaymentPurpose purpose,
        @Schema(description = "Funding source for the payment; nullable when not applicable.") PaymentFundingSource fundingSource,
        Long appointmentId,
        @Schema(description = "Current appointment status when this payment is for an appointment; null for wallet top-ups.", example = "CONFIRMED")
        AppointmentStatus appointmentStatus,
        Long doctorId,
        @Schema(description = "Immutable doctor allocation snapshot in Toman (IRT); null for wallet top-ups.", example = "450000.00")
        BigDecimal doctorAllocationAmount,
        @Schema(description = "Immutable Hamyar commission snapshot in Toman (IRT); null for wallet top-ups.", example = "50000.00")
        BigDecimal hamyarCommissionAmount,
        @Schema(description = "Commission rate percentage captured for this payment; null for wallet top-ups.", example = "10.00")
        BigDecimal commissionRate) {
}
