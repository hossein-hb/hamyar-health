package ir.ArkByte.hamyar.appointment.api.dto;

import java.math.BigDecimal;
import java.time.Instant;

import io.swagger.v3.oas.annotations.media.Schema;
import ir.ArkByte.hamyar.appointment.domain.AppointmentStatus;
import ir.ArkByte.hamyar.appointment.domain.ConsultationType;
import ir.ArkByte.hamyar.doctor.api.dto.DoctorSummaryResponse;

/** Compact appointment projection used by list endpoints and the daily schedule (API 2.3.1, 3.5.3). */
@Schema(description = "Compact appointment projection used by the list endpoints and the daily "
        + "schedule.")
public record AppointmentSummaryResponse(
        @Schema(description = "Appointment id.", example = "501",
                requiredMode = Schema.RequiredMode.REQUIRED)
        Long id,
        @Schema(description = "Lifecycle state.", example = "CONFIRMED",
                allowableValues = {"PENDING", "CONFIRMED", "CANCELLED", "COMPLETED", "PENDING_PAYMENT", "EXPIRED"},
                requiredMode = Schema.RequiredMode.REQUIRED)
        AppointmentStatus status,
        @Schema(description = "Concrete delivery mode.", example = "IN_PERSON",
                allowableValues = {"IN_PERSON", "VIRTUAL"},
                requiredMode = Schema.RequiredMode.REQUIRED)
        ConsultationType sessionType,
        @Schema(description = "Doctor of the appointment.",
                requiredMode = Schema.RequiredMode.REQUIRED)
        DoctorSummaryResponse doctor,
        @Schema(description = "Patient of the appointment; null in the patient's own view.",
                requiredMode = Schema.RequiredMode.NOT_REQUIRED)
        PatientSummaryResponse patient,
        @Schema(description = "Start of the appointment (ISO-8601, UTC).",
                example = "2026-11-12T08:00:00Z", format = "date-time",
                requiredMode = Schema.RequiredMode.REQUIRED)
        Instant startAt,
        @Schema(description = "End of the appointment (ISO-8601, UTC).",
                example = "2026-11-12T08:30:00Z", format = "date-time",
                requiredMode = Schema.RequiredMode.REQUIRED)
        Instant endAt,
        @Schema(description = "Price snapshot captured at booking time in whole Toman (IRT); null "
                + "only for legacy appointments booked before pricing snapshots.",
                example = "400000", requiredMode = Schema.RequiredMode.NOT_REQUIRED)
        BigDecimal priceAmount,
        @Schema(description = "Currency of the price snapshot; always `IRT` (Toman); null only for "
                + "legacy appointments.", example = "IRT",
                requiredMode = Schema.RequiredMode.NOT_REQUIRED)
        String priceCurrency,
        @Schema(description = "Deadline by which a PENDING_PAYMENT appointment must be paid; null "
                + "for confirmed, legacy or already decided appointments.",
                example = "2026-11-12T08:15:00Z", format = "date-time",
                requiredMode = Schema.RequiredMode.NOT_REQUIRED)
        Instant paymentExpiresAt) {
}
