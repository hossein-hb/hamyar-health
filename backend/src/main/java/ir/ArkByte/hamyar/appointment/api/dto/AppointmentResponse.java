package ir.ArkByte.hamyar.appointment.api.dto;

import java.time.Instant;

import ir.ArkByte.hamyar.appointment.domain.AppointmentStatus;
import ir.ArkByte.hamyar.appointment.domain.ConsultationType;
import ir.ArkByte.hamyar.doctor.api.dto.DoctorSummaryResponse;

/**
 * Full appointment projection (API 3.5). The address and join URL are deliberately absent: they
 * come only from the session endpoint 3.5.9. {@code patient} is null in the patient view.
 */
public record AppointmentResponse(
        Long id,
        AppointmentStatus status,
        DoctorSummaryResponse doctor,
        PatientSummaryResponse patient,
        Instant startAt,
        Instant endAt,
        ConsultationType sessionType,
        String reason,
        boolean assessmentShared,
        Long rescheduledFromId,
        Instant cancelledAt,
        PersonRefResponse cancelledBy,
        String cancellationReason,
        Instant createdAt) {
}
