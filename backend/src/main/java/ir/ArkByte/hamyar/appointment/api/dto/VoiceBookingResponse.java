package ir.ArkByte.hamyar.appointment.api.dto;

/** Result of POST /voice-assistant/appointments: transcript plus the persisted proposal (API 3.6.1). */
public record VoiceBookingResponse(
        String transcript,
        BookingProposalResponse proposal) {
}
