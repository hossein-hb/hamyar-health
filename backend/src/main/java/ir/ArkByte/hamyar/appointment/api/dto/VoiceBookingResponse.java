package ir.ArkByte.hamyar.appointment.api.dto;

import io.swagger.v3.oas.annotations.media.Schema;

/** Result of POST /voice-assistant/appointments: transcript plus the persisted proposal (API 3.6.1). */
@Schema(description = "Result of `POST /voice-assistant/appointments`: transcript plus the "
        + "persisted proposal.")
public record VoiceBookingResponse(
        @Schema(description = "Speech-to-text transcript of the request.",
                example = "یک نوبت داخلی برای فردا صبح می‌خواهم.",
                requiredMode = Schema.RequiredMode.REQUIRED)
        String transcript,
        @Schema(description = "Proposal created from the request.",
                requiredMode = Schema.RequiredMode.REQUIRED)
        BookingProposalResponse proposal) {
}
