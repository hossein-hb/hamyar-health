package ir.ArkByte.hamyar.payment.api.dto;

import java.math.BigDecimal;
import java.time.Instant;

import ir.ArkByte.hamyar.payment.domain.RefundStatus;
import io.swagger.v3.oas.annotations.media.Schema;

/** Patient-safe view; provider references and internal failure details are deliberately omitted. */
@Schema(description = "Patient-safe refund history item. Retry timing, provider references, internal claims, and internal failure details are not exposed.")
public record PatientRefundResponse(
        @Schema(example = "101") Long id,
        @Schema(example = "51") Long paymentId,
        @Schema(description = "Refund amount in Toman (IRT).", example = "12500.00") BigDecimal amount,
        @Schema(description = "Currency code.", example = "IRT") String currency,
        @Schema(description = "Public lifecycle state.", example = "PENDING") RefundStatus status,
        @Schema(description = "Safe public retry state code; null except when status is FAILED or EXHAUSTED.", allowableValues = {"REFUND_RETRY_PENDING", "REFUND_RETRY_EXHAUSTED"}, example = "REFUND_RETRY_PENDING", nullable = true) String publicFailureCode,
        @Schema(description = "Safe user-facing status message; does not expose internal retry diagnostics.", example = "بازپرداخت در صف پردازش قرار دارد.") String statusMessage,
        @Schema(description = "Creation time in ISO-8601 UTC.", example = "2026-12-15T10:00:00Z", format = "date-time") Instant createdAt,
        @Schema(description = "Last update time in ISO-8601 UTC.", example = "2026-12-15T10:00:00Z", format = "date-time") Instant updatedAt,
        @Schema(description = "Completion time in ISO-8601 UTC; null before completion.", example = "2026-12-15T10:01:00Z", format = "date-time", nullable = true) Instant completedAt) {
}
