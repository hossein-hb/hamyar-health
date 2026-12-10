package ir.ArkByte.hamyar.payment.api.dto;

import java.math.BigDecimal;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

@Schema(description = "Starts a payment in Toman (IRT). For example, amount 50000.00 means 50,000 Toman.")
public record PaymentInitiateRequest(
        @Schema(description = "Positive amount in Toman (IRT), exact to two decimals; 50000.00 means 50,000 Toman.",
                example = "50000.00", requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull @DecimalMin(value = "0.01") @Digits(integer = 17, fraction = 2)
        BigDecimal amount,
        @Schema(description = "Optional payment description.", example = "Wallet top-up")
        @Size(max = 500) String description) {
}
