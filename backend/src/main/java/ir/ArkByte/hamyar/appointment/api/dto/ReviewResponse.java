package ir.ArkByte.hamyar.appointment.api.dto;

import java.time.Instant;

/** Public approved review of a doctor (API 4.3.3). Deliberately carries no patient identity. */
public record ReviewResponse(
        Long id,
        Short rating,
        String comment,
        Instant createdAt) {
}
