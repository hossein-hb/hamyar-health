package ir.ArkByte.hamyar.payment.api.dto;

import java.math.BigDecimal;
import java.time.Instant;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * Patient-safe financial transaction history entry derived from existing payment, cancellation
 * and refund records. It never creates a second financial ledger record.
 */
@Schema(description = "Patient financial history entry: an appointment payment or an appointment "
        + "cancellation refund, derived from existing payment and refund records.")
public record PatientFinancialTransactionResponse(
        @Schema(description = "Entry kind.", allowableValues = {"APPOINTMENT_PAYMENT", "APPOINTMENT_REFUND"},
                example = "APPOINTMENT_REFUND", requiredMode = Schema.RequiredMode.REQUIRED)
        String entryType,
        @Schema(description = "Payment id for payments, refund id for refunds.", example = "101",
                requiredMode = Schema.RequiredMode.REQUIRED)
        Long id,
        @Schema(description = "Linked payment id.", example = "51", requiredMode = Schema.RequiredMode.REQUIRED)
        Long paymentId,
        @Schema(description = "Linked appointment id.", example = "501",
                requiredMode = Schema.RequiredMode.REQUIRED)
        Long appointmentId,
        @Schema(description = "Refund id for refund entries; null for payment entries.", example = "101",
                requiredMode = Schema.RequiredMode.NOT_REQUIRED)
        Long refundId,
        @Schema(description = "GROSS payment amount or refund amount in Toman (IRT). For a refund entry "
                + "this is the actual refund requested/completed according to status.",
                example = "25200.00", requiredMode = Schema.RequiredMode.REQUIRED)
        BigDecimal amount,
        @Schema(description = "Captured GROSS amount of the original payment in Toman (IRT).",
                example = "28000.00", requiredMode = Schema.RequiredMode.NOT_REQUIRED)
        BigDecimal capturedAmount,
        @Schema(description = "Currency code; always IRT.", example = "IRT",
                requiredMode = Schema.RequiredMode.REQUIRED)
        String currency,
        @Schema(description = "Payment status for payment entries or refund status for refund entries.",
                example = "SUCCEEDED", requiredMode = Schema.RequiredMode.REQUIRED)
        String status,
        @Schema(description = "Safe user-facing status message for refund entries.",
                requiredMode = Schema.RequiredMode.NOT_REQUIRED)
        String statusMessage,
        @Schema(description = "Safe public refund retry code; null except for failed/exhausted refunds.",
                requiredMode = Schema.RequiredMode.NOT_REQUIRED)
        String publicFailureCode,
        @Schema(description = "Refund destination for refund entries: WALLET or GATEWAY.",
                allowableValues = {"WALLET", "GATEWAY"}, requiredMode = Schema.RequiredMode.NOT_REQUIRED)
        String refundDestination,
        @Schema(description = "Doctor NET allocation in Toman (IRT); null for legacy payments.",
                example = "25000.00", requiredMode = Schema.RequiredMode.NOT_REQUIRED)
        BigDecimal doctorAllocationAmount,
        @Schema(description = "Platform commission added on top of the doctor NET fee, in Toman (IRT).",
                example = "3000.00", requiredMode = Schema.RequiredMode.NOT_REQUIRED)
        BigDecimal hamyarCommissionAmount,
        @Schema(description = "Commission rate percentage applied to the doctor NET fee.",
                example = "12.00", requiredMode = Schema.RequiredMode.NOT_REQUIRED)
        BigDecimal commissionRate,
        @Schema(description = "Cancellation penalty retained from the gross captured amount, in Toman (IRT).",
                example = "2800.00", requiredMode = Schema.RequiredMode.NOT_REQUIRED)
        BigDecimal cancellationPenaltyAmount,
        @Schema(description = "Entry creation time in ISO-8601 UTC.",
                requiredMode = Schema.RequiredMode.REQUIRED)
        Instant createdAt,
        @Schema(description = "Capture time for payments or completion time for refunds.",
                requiredMode = Schema.RequiredMode.NOT_REQUIRED)
        Instant completedAt,
        @Schema(description = "Safe human-readable description.", requiredMode = Schema.RequiredMode.NOT_REQUIRED)
        String description) {
}
