package ir.ArkByte.hamyar.payment.api.dto;

import java.math.BigDecimal;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "Internal simulated doctor account summary. No bank payout or settlement is implied.")
public record DoctorFinancialSummaryResponse(
        @Schema(description = "Authenticated doctor's id.", example = "42") Long doctorId,
        @Schema(description = "Internal available balance in Toman (IRT), before the withdrawal debt-aware limit is applied.", example = "100000.00") BigDecimal availableBalance,
        @Schema(description = "Outstanding doctor debt in Toman (IRT).", example = "25000.00") BigDecimal outstandingDebt,
        @Schema(description = "Currency code.", example = "IRT") String currency,
        @Schema(description = "Accounting execution mode; no external settlement occurs.", example = "SIMULATED") String executionMode) {
}
