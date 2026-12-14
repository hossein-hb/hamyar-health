package ir.ArkByte.hamyar.doctor.api.dto;

import java.math.BigDecimal;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;

@Schema(description = "Doctor's Toman consultation prices by supported session type.")
public record DoctorPricingRequest(
        @Schema(description = "Positive in-person consultation fee in Toman; null disables this type.", example = "500000.00")
        @DecimalMin("0.01") @Digits(integer = 17, fraction = 2) BigDecimal inPersonFee,
        @Schema(description = "Positive virtual consultation fee in Toman; null disables this type.", example = "400000.00")
        @DecimalMin("0.01") @Digits(integer = 17, fraction = 2) BigDecimal virtualFee) {
}
