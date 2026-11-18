package ir.ArkByte.hamyar.appointment.api.dto;

import ir.ArkByte.hamyar.appointment.domain.ConsultationType;

/** Body of PUT /voice-assistant/appointments/{proposalId} (API 3.6.3). Null means unchanged. */
public record UpdateBookingProposalRequest(
        Long doctorId,
        Long slotId,
        ConsultationType sessionType) {
}
