package ir.ArkByte.hamyar.appointment.api.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

import io.swagger.v3.oas.annotations.media.Schema;
import ir.ArkByte.hamyar.appointment.domain.AppointmentStatus;
import ir.ArkByte.hamyar.appointment.domain.ConsultationType;
import ir.ArkByte.hamyar.doctor.api.dto.DoctorSummaryResponse;

/**
 * Full appointment projection (API 3.5). The address and join URL are deliberately absent: they
 * come only from the session endpoint 3.5.9. {@code patient} is null in the patient view.
 */
@Schema(description = "Full appointment projection. The clinic address and the join URL are "
        + "deliberately absent: they come only from `GET /appointments/{id}/session`. `patient` is "
        + "null in the patient's own view.")
public record AppointmentResponse(
        @Schema(description = "Appointment id.", example = "501",
                requiredMode = Schema.RequiredMode.REQUIRED)
        Long id,
        @Schema(description = "Lifecycle state.", example = "CONFIRMED",
                allowableValues = {"PENDING", "CONFIRMED", "CANCELLED", "COMPLETED", "PENDING_PAYMENT", "EXPIRED"},
                requiredMode = Schema.RequiredMode.REQUIRED)
        AppointmentStatus status,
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
        @Schema(description = "Concrete delivery mode.", example = "VIRTUAL",
                allowableValues = {"IN_PERSON", "VIRTUAL"},
                requiredMode = Schema.RequiredMode.REQUIRED)
        ConsultationType sessionType,
        @Schema(description = "Reason the patient gave when booking.",
                example = "درد مداوم زانو بعد از ورزش.",
                requiredMode = Schema.RequiredMode.NOT_REQUIRED)
        String reason,
        @Schema(description = "Whether the patient shared an assessment summary with the doctor.",
                example = "true", requiredMode = Schema.RequiredMode.REQUIRED)
        boolean assessmentShared,
        @Schema(description = "Id of the appointment this one was rescheduled from; null for a "
                + "first booking.", example = "412",
                requiredMode = Schema.RequiredMode.NOT_REQUIRED)
        Long rescheduledFromId,
        @Schema(description = "Moment the appointment was cancelled; null while active.",
                example = "2026-11-11T10:00:00Z", format = "date-time",
                requiredMode = Schema.RequiredMode.NOT_REQUIRED)
        Instant cancelledAt,
        @Schema(description = "Who cancelled the appointment; null while active.",
                requiredMode = Schema.RequiredMode.NOT_REQUIRED)
        PersonRefResponse cancelledBy,
        @Schema(description = "Cancellation reason given by the canceller.",
                example = "پیش‌آمد کاری پیش آمد.",
                requiredMode = Schema.RequiredMode.NOT_REQUIRED)
        String cancellationReason,
        @Schema(description = "Moment the appointment was created.",
                example = "2026-11-09T12:20:00Z", format = "date-time",
                requiredMode = Schema.RequiredMode.REQUIRED)
        Instant createdAt,
        @Schema(description = "Moment the appointment was last updated.",
                example = "2026-11-09T12:20:00Z", format = "date-time",
                requiredMode = Schema.RequiredMode.NOT_REQUIRED)
        Instant updatedAt,
        @Schema(description = "Ids of the appointment reminders; empty before payment confirms "
                + "a PENDING_PAYMENT booking.", example = "[61]",
                requiredMode = Schema.RequiredMode.REQUIRED)
        List<Long> reminderIds,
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
        Instant paymentExpiresAt,
        @Schema(description = "Privacy-safe summary of the linked appointment payment; null when "
                + "no appointment payment exists.", requiredMode = Schema.RequiredMode.NOT_REQUIRED)
        AppointmentPaymentSummaryResponse payment) {
}
