package ir.ArkByte.hamyar.payment.api.dto;

import java.math.BigDecimal;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

@Schema(description = "Cancellation penalty rule. Among thresholds not greater than remaining minutes, the largest threshold applies.")
public record CancellationRuleRequest(
        @NotNull @Min(0)
        @Schema(description = "Minimum whole minutes remaining before the appointment start for this rule to match.", example = "120")
        Integer minimumMinutesBefore,
        @NotNull @DecimalMin("0.00") @Digits(integer = 3, fraction = 2)
        @Schema(description = "Penalty percentage, 0.00 through 100.00.", example = "10.00")
        BigDecimal penaltyRate) {
}
