package ir.ArkByte.hamyar.appointment.api.dto;

import ir.ArkByte.hamyar.appointment.domain.ConsultationType;
import jakarta.validation.constraints.NotNull;

/** Body of PATCH /appointments/{id}/reschedule (API 3.5.5). */
public record RescheduleAppointmentRequest(
        @NotNull Long slotId,
        ConsultationType sessionType) {
}
