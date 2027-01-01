package ir.ArkByte.hamyar.payment.api.dto;

import java.math.BigDecimal;
import java.time.Instant;

import ir.ArkByte.hamyar.payment.domain.RefundRequestStatus;
import ir.ArkByte.hamyar.payment.domain.RefundStatus;

/** Safe patient-facing view of a refund request and its execution state. */
public record PatientRefundRequestResponse(
        Long id,
        Long paymentId,
        Long appointmentId,
        BigDecimal amount,
        String currency,
        String reason,
        RefundRequestStatus status,
        String statusMessage,
        String executionMode,
        String decisionReason,
        Instant decidedAt,
        Long refundId,
        RefundStatus refundStatus,
        Instant createdAt,
        Instant updatedAt,
        Instant completedAt) {
}
