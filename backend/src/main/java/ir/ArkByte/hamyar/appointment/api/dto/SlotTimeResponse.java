package ir.ArkByte.hamyar.appointment.api.dto;

import java.time.Instant;

/** Time window of a slot inside previews and booking proposals (API 3.5.1, 3.6). */
public record SlotTimeResponse(
        Long id,
        Instant startAt,
        Instant endAt) {
}
