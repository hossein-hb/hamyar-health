package ir.ArkByte.hamyar.appointment.api.dto;

import java.time.Instant;

import ir.ArkByte.hamyar.appointment.domain.AppointmentStatus;
import ir.ArkByte.hamyar.appointment.domain.ConsultationType;
import ir.ArkByte.hamyar.doctor.api.dto.DoctorSummaryResponse;

/** Compact appointment projection used by list endpoints and the daily schedule (API 2.3.1, 3.5.3). */
public record AppointmentSummaryResponse(
        Long id,
        AppointmentStatus status,
        ConsultationType sessionType,
        DoctorSummaryResponse doctor,
        PatientSummaryResponse patient,
        Instant startAt,
        Instant endAt) {
}
