package ir.ArkByte.hamyar.payment.api.dto;

import java.math.BigDecimal;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;

@Schema(description = "A new version of the configurable appointment commission policy. Rate is percent, not a currency amount.")
public record CommissionPolicyRequest(
        @NotNull @DecimalMin("0.00") @Digits(integer = 3, fraction = 2)
        @Schema(description = "Platform commission percentage, from 0.00 up to but not including 100.00.", example = "10.00")
        BigDecimal rate) {
}
