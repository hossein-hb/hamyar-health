package ir.ArkByte.hamyar.payment.api.dto;

import java.time.Instant;

import ir.ArkByte.hamyar.payment.domain.PaymentLogEvent;

public record PaymentLogResponse(
        Long id,
        PaymentLogEvent event,
        String actor,
        String message,
        String metadata,
        Instant createdAt) {
}
