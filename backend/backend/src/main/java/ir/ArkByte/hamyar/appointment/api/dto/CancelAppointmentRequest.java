package ir.ArkByte.hamyar.appointment.api.dto;

import jakarta.validation.constraints.Size;

/** Body of PATCH /appointments/{id}/cancel (API 3.5.6). */
public record CancelAppointmentRequest(
        @Size(max = 255) String reason) {
}
