package ir.ArkByte.hamyar.payment.api.dto;

import java.math.BigDecimal;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "Hamyar's dedicated simulated accounting balance and period financial indicators. "
        + "The balance is not a bank balance and period indicators are not the same as platform revenue.")
public record PlatformFinancialSummaryResponse(
        @Schema(description = "Current dedicated platform accounting balance in Toman (IRT), read from the account row.",
                example = "50000.00") BigDecimal balance,
        @Schema(description = "Currency code.", example = "IRT") String currency,
        @Schema(description = "Simulated accounting mode; no settlement occurs.", example = "SIMULATED") String executionMode,
        @Schema(description = "Sum of captured successful appointment payments in the period, before refunds.",
                example = "400000.00") BigDecimal successfulIncomingPayments,
        @Schema(description = "Sum of completed (SUCCEEDED) refunds in the period.", example = "28000.00")
        BigDecimal totalRefunds,
        @Schema(description = "Net platform ledger change in the period: commissions and penalties minus reversals.",
                example = "3000.00") BigDecimal netPlatformRevenue) {
}
