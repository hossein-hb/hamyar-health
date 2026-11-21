package ir.ArkByte.hamyar.appointment.api.dto;

/** Body of POST /voice-assistant/appointments/{proposalId}/confirm (API 3.6.4). */
public record ConfirmBookingProposalRequest(
        Boolean shareSummaryWithDoctor) {
}
