package ir.ArkByte.hamyar.appointment.api.dto;

import java.math.BigDecimal;
import java.time.Instant;

import io.swagger.v3.oas.annotations.media.Schema;
import ir.ArkByte.hamyar.payment.domain.PaymentStatus;

/**
 * Privacy-safe payment summary of an appointment. Internal payment identifiers, gateway data and
 * moderation fields are deliberately absent, while the financial split stays distinguishable.
 */
@Schema(description = "Safe appointment payment summary for the patient and the assigned doctor.")
public record AppointmentPaymentSummaryResponse(
        @Schema(description = "Current lifecycle state of the appointment payment.",
                example = "APPROVED", requiredMode = Schema.RequiredMode.REQUIRED)
        PaymentStatus status,
        @Schema(description = "GROSS payment amount paid by the patient in Toman (IRT).",
                example = "28000.00", requiredMode = Schema.RequiredMode.REQUIRED)
        BigDecimal amount,
        @Schema(description = "Payment currency; always `IRT` (Toman).", example = "IRT",
                requiredMode = Schema.RequiredMode.REQUIRED)
        String currency,
        @Schema(description = "Successful capture time in ISO-8601 UTC; null before capture.",
                example = "2026-11-12T08:05:00Z", format = "date-time",
                requiredMode = Schema.RequiredMode.NOT_REQUIRED)
        Instant paidAt,
        @Schema(description = "Doctor NET allocation in Toman (IRT); null for legacy payments.",
                example = "25000.00", requiredMode = Schema.RequiredMode.NOT_REQUIRED)
        BigDecimal doctorAllocationAmount,
        @Schema(description = "Platform commission added on top of the doctor NET fee, in Toman (IRT); "
                + "null for legacy payments.", example = "3000.00",
                requiredMode = Schema.RequiredMode.NOT_REQUIRED)
        BigDecimal hamyarCommissionAmount,
        @Schema(description = "Commission rate percentage applied to the doctor NET fee; null for "
                + "legacy payments.", example = "12.00", requiredMode = Schema.RequiredMode.NOT_REQUIRED)
        BigDecimal commissionRate) {
}
