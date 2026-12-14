package ir.ArkByte.hamyar.payment.api.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "Immutable, versioned cancellation policy. Currency amounts in resulting decisions are Toman (IRT); rates are percentages.")
public record CancellationPolicyResponse(Long id, Long version, boolean active,
                                         BigDecimal hamyarPenaltyShareRate,
                                         BigDecimal doctorPenaltyShareRate,
                                         List<Rule> patientRules, List<Rule> doctorRules,
                                         Instant createdAt) {
    public record Rule(Integer minimumMinutesBefore, BigDecimal penaltyRate) { }
}
