package ir.ArkByte.hamyar.doctor.api.dto;

import java.math.BigDecimal;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * Doctor's Toman consultation prices by supported session type.
 *
 * <p>The range and whole-Toman rule depend on {@code hamyar.pricing.min-fee-toman} and
 * {@code hamyar.pricing.max-fee-toman}, so they are validated in the service together with the
 * localized {@code 422 VAL-010} field errors.</p>
 */
@Schema(description = "Doctor's Toman consultation prices by supported session type. Each non-null "
        + "fee must be a whole Toman amount inside the configured min/max range; null disables "
        + "booking that session type.")
public record DoctorPricingRequest(
        @Schema(description = "In-person consultation fee in whole Toman; null disables booking "
                + "this session type.", example = "500000",
                requiredMode = Schema.RequiredMode.NOT_REQUIRED)
        BigDecimal inPersonFee,
        @Schema(description = "Virtual consultation fee in whole Toman; null disables booking "
                + "this session type.", example = "400000",
                requiredMode = Schema.RequiredMode.NOT_REQUIRED)
        BigDecimal virtualFee) {
}
