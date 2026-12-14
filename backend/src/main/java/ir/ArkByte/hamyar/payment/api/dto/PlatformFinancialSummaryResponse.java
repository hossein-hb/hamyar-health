package ir.ArkByte.hamyar.payment.api.dto;

import java.math.BigDecimal;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "Hamyar's dedicated simulated accounting balance. It is not a bank balance.")
public record PlatformFinancialSummaryResponse(BigDecimal balance, String currency,
                                              String executionMode) {
}
