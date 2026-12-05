package ir.ArkByte.hamyar.appointment.api.dto;

import java.time.Instant;

import io.swagger.v3.oas.annotations.media.Schema;
import ir.ArkByte.hamyar.appointment.domain.BookingProposalStatus;
import ir.ArkByte.hamyar.appointment.domain.ConsultationType;
import ir.ArkByte.hamyar.doctor.api.dto.DoctorSummaryResponse;
import ir.ArkByte.hamyar.doctor.api.dto.SpecialtyResponse;

/** Persisted, confirmable booking proposal (API 3.6, 4.1.5). */
@Schema(description = "Persisted, confirmable booking proposal produced by the voice assistant.")
public record BookingProposalResponse(
        @Schema(description = "Proposal id.", example = "88",
                requiredMode = Schema.RequiredMode.REQUIRED)
        Long id,
        @Schema(description = "Lifecycle state of the proposal.", example = "DRAFT",
                allowableValues = {"DRAFT", "CONFIRMED", "REJECTED", "EXPIRED"},
                requiredMode = Schema.RequiredMode.REQUIRED)
        BookingProposalStatus status,
        @Schema(description = "Specialty the assistant matched.", requiredMode = Schema.RequiredMode.REQUIRED)
        SpecialtyResponse specialty,
        @Schema(description = "Doctor the proposal books.", requiredMode = Schema.RequiredMode.REQUIRED)
        DoctorSummaryResponse doctor,
        @Schema(description = "Proposed slot.", requiredMode = Schema.RequiredMode.REQUIRED)
        SlotTimeResponse slot,
        @Schema(description = "Concrete delivery mode.", example = "IN_PERSON",
                allowableValues = {"IN_PERSON", "VIRTUAL"},
                requiredMode = Schema.RequiredMode.REQUIRED)
        ConsultationType sessionType,
        @Schema(description = "Assessment linked to the proposal; null when none.",
                example = "900", requiredMode = Schema.RequiredMode.NOT_REQUIRED)
        Long assessmentId,
        @Schema(description = "Appointment created when the proposal was confirmed; null while "
                + "still a draft.", example = "501",
                requiredMode = Schema.RequiredMode.NOT_REQUIRED)
        Long appointmentId,
        @Schema(description = "Moment the proposal was created.",
                example = "2026-11-10T20:10:00Z", format = "date-time",
                requiredMode = Schema.RequiredMode.REQUIRED)
        Instant createdAt) {
}
