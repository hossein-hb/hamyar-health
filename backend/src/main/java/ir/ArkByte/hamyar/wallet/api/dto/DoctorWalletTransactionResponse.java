package ir.ArkByte.hamyar.wallet.api.dto;

import java.math.BigDecimal;
import java.time.Instant;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "Immutable doctor wallet ledger entry in Toman (IRT). Every posted entry is COMPLETED; pending or editable states do not exist in this ledger.")
public record DoctorWalletTransactionResponse(
        @Schema(description = "Ledger entry id.", example = "201") Long id,
        @Schema(description = "Existing doctor financial transaction type.", example = "APPOINTMENT_EARNING") String transactionType,
        @Schema(description = "Effect on the wallet: CREDIT, DEBIT, DEBT_INCREASE, or DEBT_DECREASE.", example = "CREDIT") String direction,
        @Schema(description = "Transaction amount in Toman (IRT).", example = "450000.00") BigDecimal amount,
        @Schema(description = "Available wallet balance after this entry, in Toman (IRT).", example = "450000.00") BigDecimal balanceAfter,
        @Schema(description = "Outstanding debt after this entry, in Toman (IRT).", example = "0.00") BigDecimal outstandingDebtAfter,
        @Schema(description = "Currency code.", example = "IRT") String currency,
        @Schema(description = "Ledger entry status. Posted entries are always COMPLETED.", example = "COMPLETED") String status,
        @Schema(description = "Reference kind such as PAYMENT, CANCELLATION, REFUND, or WITHDRAWAL.", example = "PAYMENT") String referenceType,
        @Schema(description = "Reference id within its kind.", example = "51") Long referenceId,
        Long appointmentId,
        Long paymentId,
        Long withdrawalId,
        @Schema(description = "Creation time in ISO-8601 UTC.", example = "2026-12-15T10:00:00Z", format = "date-time") Instant createdAt,
        @Schema(description = "Simulated internal accounting mode.", example = "SIMULATED") String executionMode) {
}
