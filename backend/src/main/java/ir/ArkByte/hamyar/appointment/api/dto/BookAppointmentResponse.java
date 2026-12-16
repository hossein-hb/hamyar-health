package ir.ArkByte.hamyar.appointment.api.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

import io.swagger.v3.oas.annotations.media.Schema;
import ir.ArkByte.hamyar.appointment.domain.AppointmentStatus;
import ir.ArkByte.hamyar.appointment.domain.ConsultationType;
import ir.ArkByte.hamyar.doctor.api.dto.DoctorSummaryResponse;

/** Result of POST /appointments (API 3.5.2). */
@Schema(description = "Result of `POST /appointments`.")
public record BookAppointmentResponse(
        @Schema(description = "Id of the new appointment.", example = "501",
                requiredMode = Schema.RequiredMode.REQUIRED)
        Long id,
        @Schema(description = "Lifecycle state of the new appointment; new bookings start as "
                + "`PENDING_PAYMENT`.", example = "PENDING_PAYMENT",
                allowableValues = {"PENDING", "CONFIRMED", "CANCELLED", "COMPLETED", "PENDING_PAYMENT", "EXPIRED"},
                requiredMode = Schema.RequiredMode.REQUIRED)
        AppointmentStatus status,
        @Schema(description = "Concrete delivery mode.", example = "VIRTUAL",
                allowableValues = {"IN_PERSON", "VIRTUAL"},
                requiredMode = Schema.RequiredMode.REQUIRED)
        ConsultationType sessionType,
        @Schema(description = "Doctor of the appointment.",
                requiredMode = Schema.RequiredMode.REQUIRED)
        DoctorSummaryResponse doctor,
        @Schema(description = "Start of the appointment (ISO-8601, UTC).",
                example = "2026-11-12T08:00:00Z", format = "date-time",
                requiredMode = Schema.RequiredMode.REQUIRED)
        Instant startAt,
        @Schema(description = "End of the appointment (ISO-8601, UTC).",
                example = "2026-11-12T08:30:00Z", format = "date-time",
                requiredMode = Schema.RequiredMode.REQUIRED)
        Instant endAt,
        @Schema(description = "Whether an assessment summary was shared with the doctor.",
                example = "true", requiredMode = Schema.RequiredMode.REQUIRED)
        boolean assessmentShared,
        @Schema(description = "Id of the appointment this one was rescheduled from; null for a "
                + "first booking.", example = "412",
                requiredMode = Schema.RequiredMode.NOT_REQUIRED)
        Long rescheduledFromId,
        @Schema(description = "Ids of the reminders created for this appointment; empty for a "
                + "new PENDING_PAYMENT booking because the reminder starts after payment confirms "
                + "the appointment.", example = "[]",
                requiredMode = Schema.RequiredMode.REQUIRED)
        List<Long> reminderIds,
        @Schema(description = "Price snapshot captured at booking time in whole Toman (IRT).",
                example = "400000", requiredMode = Schema.RequiredMode.REQUIRED)
        BigDecimal priceAmount,
        @Schema(description = "Currency of the price snapshot; always `IRT` (Toman).",
                example = "IRT", requiredMode = Schema.RequiredMode.REQUIRED)
        String priceCurrency,
        @Schema(description = "Deadline by which the PENDING_PAYMENT appointment must be paid; "
                + "null only when no payment hold is active.",
                example = "2026-11-12T08:15:00Z", format = "date-time",
                requiredMode = Schema.RequiredMode.NOT_REQUIRED)
        Instant paymentExpiresAt) {
}
