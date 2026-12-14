package ir.ArkByte.hamyar.payment.api.dto;

import java.math.BigDecimal;
import java.time.Instant;

import ir.ArkByte.hamyar.payment.domain.CancellationActor;
import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "Immutable cancellation decision in simulated financial accounting; all amounts are Toman (IRT).")
public record CancellationResponse(Long id, Long appointmentId, Long paymentId,
                                   CancellationActor actor, Long policyVersion,
                                   Integer selectedRuleMinutes, BigDecimal penaltyAmount,
                                   BigDecimal hamyarPenaltyAmount, BigDecimal doctorPenaltyAmount,
                                   BigDecimal doctorCancellationPenalty,
                                   BigDecimal refundableAmount, RefundResponse refund,
                                   String currency, Instant createdAt) {
}
