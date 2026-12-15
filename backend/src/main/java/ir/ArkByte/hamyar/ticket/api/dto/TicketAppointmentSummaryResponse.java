package ir.ArkByte.hamyar.ticket.api.dto;

import java.time.Instant;

import ir.ArkByte.hamyar.appointment.domain.AppointmentStatus;
import ir.ArkByte.hamyar.appointment.domain.ConsultationType;
import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "Summary of the appointment linked to a ticket.")
public record TicketAppointmentSummaryResponse(
        Long id,
        Instant startAt,
        Instant endAt,
        ConsultationType sessionType,
        AppointmentStatus status,
        String doctorName,
        String patientName) {
}
