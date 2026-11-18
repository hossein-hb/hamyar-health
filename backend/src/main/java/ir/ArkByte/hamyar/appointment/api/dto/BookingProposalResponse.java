package ir.ArkByte.hamyar.appointment.api.dto;

import java.time.Instant;

import ir.ArkByte.hamyar.appointment.domain.BookingProposalStatus;
import ir.ArkByte.hamyar.appointment.domain.ConsultationType;
import ir.ArkByte.hamyar.doctor.api.dto.DoctorSummaryResponse;
import ir.ArkByte.hamyar.doctor.api.dto.SpecialtyResponse;

/** Persisted, confirmable booking proposal (API 3.6, 4.1.5). */
public record BookingProposalResponse(
        Long id,
        BookingProposalStatus status,
        SpecialtyResponse specialty,
        DoctorSummaryResponse doctor,
        SlotTimeResponse slot,
        ConsultationType sessionType,
        Long assessmentId,
        Long appointmentId,
        Instant createdAt) {
}
