package ir.ArkByte.hamyar.doctor.api.dto;

import java.math.BigDecimal;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "Doctor's configured consultation prices and the accepted limits. Amounts are "
        + "whole Toman (IRT), not bank settlement amounts.")
public record DoctorPricingResponse(
        @Schema(description = "Doctor id.", example = "12",
                requiredMode = Schema.RequiredMode.REQUIRED)
        Long doctorId,
        @Schema(description = "In-person consultation fee; null means in-person bookings are disabled.",
                example = "500000", requiredMode = Schema.RequiredMode.NOT_REQUIRED)
        BigDecimal inPersonFee,
        @Schema(description = "Virtual consultation fee; null means virtual bookings are disabled.",
                example = "400000", requiredMode = Schema.RequiredMode.NOT_REQUIRED)
        BigDecimal virtualFee,
        @Schema(description = "Currency of the fees; always `IRT` (Toman).", example = "IRT",
                requiredMode = Schema.RequiredMode.REQUIRED)
        String currency,
        @Schema(description = "Minimum accepted fee in whole Toman from the server configuration.",
                example = "10000", requiredMode = Schema.RequiredMode.REQUIRED)
        BigDecimal minFee,
        @Schema(description = "Maximum accepted fee in whole Toman from the server configuration.",
                example = "10000000", requiredMode = Schema.RequiredMode.REQUIRED)
        BigDecimal maxFee) {
}
