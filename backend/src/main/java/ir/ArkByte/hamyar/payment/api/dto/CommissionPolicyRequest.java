package ir.ArkByte.hamyar.payment.api.dto;

import java.math.BigDecimal;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;

@Schema(description = "A new version of the configurable appointment commission policy. Rate is percent, not a currency amount.")
public record CommissionPolicyRequest(
        @NotNull @DecimalMin("0.00") @Digits(integer = 3, fraction = 2)
        @Schema(description = "Required platform commission percentage from 0.00 inclusive to 100.00 exclusive, with at most two decimals. This is a rate, not a Toman amount.", example = "10.00", requiredMode = Schema.RequiredMode.REQUIRED)
        BigDecimal rate) {
}
