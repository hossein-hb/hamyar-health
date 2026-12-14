package ir.ArkByte.hamyar.payment.api.dto;

import java.math.BigDecimal;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "Internal simulated doctor account summary. No bank payout or settlement is implied.")
public record DoctorFinancialSummaryResponse(Long doctorId, BigDecimal availableBalance,
                                             BigDecimal outstandingDebt, String currency,
                                             String executionMode) {
}
