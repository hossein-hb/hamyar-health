package ir.ArkByte.hamyar.doctor.api.dto;

import java.time.Instant;

import com.fasterxml.jackson.annotation.JsonProperty;

import ir.ArkByte.hamyar.doctor.domain.SlotSessionType;

/** Public slot projection (API 3.4.4). The meetingUrl is never part of this DTO. */
public record SlotResponse(
        Long id,
        Instant startAt,
        Instant endAt,
        SlotSessionType sessionType,
        String locationAddress,
        @JsonProperty("isBookable") boolean isBookable) {
}
