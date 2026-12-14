package ir.ArkByte.hamyar.doctor.api.dto;

import java.math.BigDecimal;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "Doctor's configured consultation prices. Amounts are Toman (IRT), not bank settlement amounts.")
public record DoctorPricingResponse(
        Long doctorId,
        BigDecimal inPersonFee,
        BigDecimal virtualFee,
        String currency) {
}
