package ir.ArkByte.hamyar.payment.api.dto;

import java.math.BigDecimal;
import java.util.List;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotEmpty;

@Schema(description = "Creates a new immutable cancellation policy version. Rules must include a zero-minute fallback for each actor. The initial penalty split is 30% Hamyar / 70% doctor unless explicitly configured otherwise.")
public record CancellationPolicyRequest(
        @Schema(description = "Required non-empty patient cancellation rules. Thresholds must be unique and include 0.", requiredMode = Schema.RequiredMode.REQUIRED)
        @NotEmpty List<@Valid CancellationRuleRequest> patientRules,
        @Schema(description = "Required non-empty doctor cancellation rules. Thresholds must be unique and include 0.", requiredMode = Schema.RequiredMode.REQUIRED)
        @NotEmpty List<@Valid CancellationRuleRequest> doctorRules,
        @Schema(description = "Hamyar share of doctor-cancellation penalty as a percentage. Supply together with doctorPenaltyShareRate; if both are omitted, the pair defaults to 30.00/70.00.", example = "30.00", requiredMode = Schema.RequiredMode.NOT_REQUIRED)
        @DecimalMin("0.00") @Digits(integer = 3, fraction = 2) BigDecimal hamyarPenaltyShareRate,
        @Schema(description = "Doctor share of doctor-cancellation penalty as a percentage. Supply together with hamyarPenaltyShareRate; the pair must total 100.00.", example = "70.00", requiredMode = Schema.RequiredMode.NOT_REQUIRED)
        @DecimalMin("0.00") @Digits(integer = 3, fraction = 2) BigDecimal doctorPenaltyShareRate) {
}
