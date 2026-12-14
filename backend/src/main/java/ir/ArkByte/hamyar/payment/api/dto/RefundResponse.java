package ir.ArkByte.hamyar.payment.api.dto;

import java.math.BigDecimal;
import java.time.Instant;

import ir.ArkByte.hamyar.payment.domain.RefundStatus;
import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "Refund request/outbox state. EXHAUSTED means automatic retries have stopped. SUCCEEDED means gateway confirmation; in the Mock adapter this confirmation is simulated, never a bank settlement.")
public record RefundResponse(Long id, Long paymentId, BigDecimal amount, String currency,
                             RefundStatus status, String executionMode, int attemptCount,
                             String gatewayReference, String failureCode, String failureMessage,
                             Instant createdAt, Instant completedAt) {
}
