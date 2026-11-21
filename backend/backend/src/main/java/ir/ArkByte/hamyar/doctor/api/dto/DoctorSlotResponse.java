package ir.ArkByte.hamyar.doctor.api.dto;

import java.time.Instant;

import com.fasterxml.jackson.annotation.JsonProperty;

import ir.ArkByte.hamyar.doctor.domain.SlotSessionType;

/** Slot owned by the logged-in doctor (API 3.4.11). */
public record DoctorSlotResponse(
        Long id,
        Instant startAt,
        Instant endAt,
        SlotSessionType sessionType,
        String locationAddress,
        @JsonProperty("isBookable") boolean isBookable,
        String meetingUrl,
        @JsonProperty("isOpen") boolean isOpen,
        Long bookedAppointmentId) {
}
