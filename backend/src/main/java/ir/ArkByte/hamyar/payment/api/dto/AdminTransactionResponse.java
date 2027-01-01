package ir.ArkByte.hamyar.payment.api.dto;

import java.math.BigDecimal;
import java.time.Instant;

import ir.ArkByte.hamyar.appointment.domain.AppointmentStatus;
import ir.ArkByte.hamyar.payment.domain.PaymentFundingSource;
import ir.ArkByte.hamyar.payment.domain.PaymentPurpose;
import ir.ArkByte.hamyar.payment.domain.PaymentStatus;
import io.swagger.v3.oas.annotations.media.Schema;

/** Read-only administrator projection of an existing payment transaction. */
@Schema(description = "Administrator transaction row. Monetary amounts are Toman (IRT).")
public record AdminTransactionResponse(
        Long id,
        @Schema(description = "Transaction amount in Toman (IRT).", example = "400000.00")
        BigDecimal amount,
        String currency,
        @Schema(description = "Current transaction lifecycle state.", example = "APPROVED")
        PaymentStatus status,
        @Schema(description = "Transaction type: appointment payment or wallet top-up.",
                example = "APPOINTMENT")
        PaymentPurpose purpose,
        PaymentFundingSource fundingSource,
        Long userId,
        String userName,
        Long doctorId,
        String doctorName,
        Long appointmentId,
        AppointmentStatus appointmentStatus,
        String gateway,
        String gatewayReference,
        String description,
        Instant createdAt,
        Instant paidAt) {
}
