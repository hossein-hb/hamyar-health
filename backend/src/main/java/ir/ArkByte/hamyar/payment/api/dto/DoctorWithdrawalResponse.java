package ir.ArkByte.hamyar.payment.api.dto;

import java.math.BigDecimal;
import java.time.Instant;

import ir.ArkByte.hamyar.payment.domain.DoctorWithdrawal;
import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "Completed simulated withdrawal. Bank identifiers are masked; this record does not represent a real transfer.")
public record DoctorWithdrawalResponse(
        @Schema(example = "31") Long id,
        @Schema(description = "Withdrawal amount in Toman (IRT).", example = "250000.00") BigDecimal amount,
        @Schema(description = "Currently always COMPLETED because execution is synchronous.", allowableValues = {"COMPLETED"}, example = "COMPLETED") String status,
        @Schema(description = "Currency code.", allowableValues = {"IRT"}, example = "IRT") String currency,
        @Schema(description = "Execution mode; no external transfer occurs.", allowableValues = {"SIMULATED"}, example = "SIMULATED") String executionMode,
        @Schema(description = "Masked card number; only the final four digits are visible.", example = "************1234") String maskedCardNumber,
        @Schema(description = "Masked Iranian IBAN; only the final four digits are visible.", example = "IR********************5678") String maskedIban,
        @Schema(description = "Doctor available balance after debit, in Toman (IRT).", example = "750000.00") BigDecimal availableBalanceAfter,
        @Schema(description = "Outstanding doctor debt after withdrawal, in Toman (IRT).", example = "0.00") BigDecimal outstandingDebtAfter,
        @Schema(description = "Creation time in ISO-8601 UTC.", example = "2026-12-15T10:00:00Z", format = "date-time") Instant createdAt,
        @Schema(description = "Synchronous simulated completion time in ISO-8601 UTC.", example = "2026-12-15T10:00:00Z", format = "date-time") Instant completedAt) {

    public static DoctorWithdrawalResponse from(DoctorWithdrawal withdrawal) {
        return new DoctorWithdrawalResponse(withdrawal.getId(), withdrawal.getAmount(),
                withdrawal.getStatus().name(), withdrawal.getCurrency(), withdrawal.getExecutionMode(),
                withdrawal.getMaskedCardNumber(), withdrawal.getMaskedIban(),
                withdrawal.getAvailableBalanceAfter(), withdrawal.getOutstandingDebtAfter(),
                withdrawal.getCreatedAt(), withdrawal.getCompletedAt());
    }
}
