package ir.ArkByte.hamyar.appointment.api.dto;

import java.math.BigDecimal;
import java.time.Instant;

import io.swagger.v3.oas.annotations.media.Schema;
import ir.ArkByte.hamyar.payment.domain.PaymentStatus;

/**
 * Privacy-safe payment summary of an appointment. Internal payment identifiers, gateway data,
 * funding details, commissions and moderation fields are deliberately absent.
 */
@Schema(description = "Safe appointment payment summary for the patient and the assigned doctor.")
public record AppointmentPaymentSummaryResponse(
        @Schema(description = "Current lifecycle state of the appointment payment.",
                example = "APPROVED", requiredMode = Schema.RequiredMode.REQUIRED)
        PaymentStatus status,
        @Schema(description = "Payment amount in Toman (IRT).", example = "400000.00",
                requiredMode = Schema.RequiredMode.REQUIRED)
        BigDecimal amount,
        @Schema(description = "Payment currency; always `IRT` (Toman).", example = "IRT",
                requiredMode = Schema.RequiredMode.REQUIRED)
        String currency,
        @Schema(description = "Successful capture time in ISO-8601 UTC; null before capture.",
                example = "2026-11-12T08:05:00Z", format = "date-time",
                requiredMode = Schema.RequiredMode.NOT_REQUIRED)
        Instant paidAt) {
}
