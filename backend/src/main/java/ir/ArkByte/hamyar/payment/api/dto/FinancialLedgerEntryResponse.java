package ir.ArkByte.hamyar.payment.api.dto;

import java.math.BigDecimal;
import java.time.Instant;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "Immutable simulated financial ledger entry in Toman (IRT).")
public record FinancialLedgerEntryResponse(
        @Schema(example = "201") Long id,
        @Schema(description = "Ledger transaction type.", example = "APPOINTMENT_EARNING") String transactionType,
        @Schema(description = "Signed or typed transaction amount in Toman (IRT).", example = "450000.00") BigDecimal amount,
        @Schema(description = "Account balance snapshot after this entry, in Toman (IRT).", example = "450000.00") BigDecimal balanceAfter,
        String referenceType,
        Long referenceId,
        Long appointmentId,
        Long paymentId,
        @Schema(description = "Creation time in ISO-8601 UTC.", example = "2026-12-15T10:00:00Z", format = "date-time") Instant createdAt,
        @Schema(description = "Simulated internal accounting mode.", example = "SIMULATED") String executionMode) {
}
