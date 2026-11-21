package ir.ArkByte.hamyar.appointment.api.dto;

import java.time.Instant;
import java.util.List;

import ir.ArkByte.hamyar.appointment.domain.AppointmentStatus;
import ir.ArkByte.hamyar.appointment.domain.ConsultationType;
import ir.ArkByte.hamyar.doctor.api.dto.DoctorSummaryResponse;

/** Result of POST /appointments (API 3.5.2). */
public record BookAppointmentResponse(
        Long id,
        AppointmentStatus status,
        ConsultationType sessionType,
        DoctorSummaryResponse doctor,
        Instant startAt,
        Instant endAt,
        boolean assessmentShared,
        Long rescheduledFromId,
        List<Long> reminderIds) {
}
