package ir.ArkByte.hamyar.payment.api.dto;

import java.math.BigDecimal;
import java.time.Instant;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "Versioned commission terms. Existing payments retain their policy snapshot.")
public record CommissionPolicyResponse(Long id, Long version, BigDecimal rate,
                                       boolean active, Instant createdAt) {
}
