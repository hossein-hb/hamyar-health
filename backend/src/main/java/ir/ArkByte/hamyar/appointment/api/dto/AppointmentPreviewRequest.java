package ir.ArkByte.hamyar.appointment.api.dto;

import ir.ArkByte.hamyar.appointment.domain.ConsultationType;
import jakarta.validation.constraints.NotNull;

/** Body of POST /appointments/preview (API 3.5.1). */
public record AppointmentPreviewRequest(
        @NotNull Long doctorId,
        @NotNull Long slotId,
        ConsultationType sessionType) {
}
