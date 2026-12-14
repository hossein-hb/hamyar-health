package ir.ArkByte.hamyar.payment.api.dto;

import java.math.BigDecimal;
import java.time.Instant;

import ir.ArkByte.hamyar.payment.domain.PaymentAllocationType;
import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "Immutable simulated split allocation for an approved appointment payment, in Toman (IRT).")
public record PaymentAllocationResponse(Long id, Long paymentId, Long appointmentId,
                                        Long doctorId, PaymentAllocationType allocationType,
                                        Long commissionPolicyVersion, BigDecimal rate,
                                        BigDecimal amount, String currency, Instant createdAt) {
}
