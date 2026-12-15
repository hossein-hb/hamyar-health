package ir.ArkByte.hamyar.payment.api.dto;

import java.math.BigDecimal;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "Hamyar's dedicated simulated accounting balance. It is not a bank balance.")
public record PlatformFinancialSummaryResponse(
        @Schema(description = "Dedicated platform accounting balance in Toman (IRT).", example = "50000.00") BigDecimal balance,
        @Schema(description = "Currency code.", example = "IRT") String currency,
        @Schema(description = "Simulated accounting mode; no settlement occurs.", example = "SIMULATED") String executionMode) {
}
