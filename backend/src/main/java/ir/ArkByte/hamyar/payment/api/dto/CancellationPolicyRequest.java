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
        @NotEmpty List<@Valid CancellationRuleRequest> patientRules,
        @NotEmpty List<@Valid CancellationRuleRequest> doctorRules,
        @DecimalMin("0.00") @Digits(integer = 3, fraction = 2) BigDecimal hamyarPenaltyShareRate,
        @DecimalMin("0.00") @Digits(integer = 3, fraction = 2) BigDecimal doctorPenaltyShareRate) {
}
