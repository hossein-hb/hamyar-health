package ir.ArkByte.hamyar.payment.api.dto;

import java.math.BigDecimal;
import java.time.Instant;

import ir.ArkByte.hamyar.payment.domain.RefundStatus;

/** Patient-safe view; provider references and internal failure details are deliberately omitted. */
public record PatientRefundResponse(Long id, Long paymentId, BigDecimal amount, String currency,
                                    RefundStatus status, String publicFailureCode,
                                    String statusMessage, Instant createdAt, Instant updatedAt,
                                    Instant completedAt) {
}
