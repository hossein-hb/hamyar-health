package ir.ArkByte.hamyar.payment.api.dto;

import java.time.Instant;

import ir.ArkByte.hamyar.payment.domain.RefundRequestStatus;

/** One auditable refund-request status transition. */
public record RefundRequestEventResponse(
        Long id,
        RefundRequestStatus fromStatus,
        RefundRequestStatus toStatus,
        Long actorId,
        String actorLabel,
        String reason,
        String metadata,
        Instant createdAt) {
}
