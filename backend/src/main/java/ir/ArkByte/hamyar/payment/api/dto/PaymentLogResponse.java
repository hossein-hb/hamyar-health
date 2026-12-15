package ir.ArkByte.hamyar.payment.api.dto;

import java.time.Instant;

import ir.ArkByte.hamyar.payment.domain.PaymentLogEvent;
import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "Administrative payment event record. Metadata is internal diagnostic data and must not be presented as a patient-facing contract.")
public record PaymentLogResponse(
        @Schema(example = "811") Long id,
        PaymentLogEvent event,
        String actor,
        String message,
        @Schema(description = "Serialized event metadata for administrator use; do not expose this field to patient interfaces.") String metadata,
        @Schema(description = "Creation time in ISO-8601 UTC.", example = "2026-12-15T10:00:00Z", format = "date-time") Instant createdAt) {
}
