package ir.ArkByte.hamyar.appointment.api.dto;

import java.math.BigDecimal;

import io.swagger.v3.oas.annotations.media.Schema;
import ir.ArkByte.hamyar.appointment.domain.ConsultationType;
import ir.ArkByte.hamyar.doctor.api.dto.DoctorSummaryResponse;

/** Side-effect-free booking summary (API 3.5.1). */
@Schema(description = "Side-effect-free booking summary.")
public record AppointmentPreviewResponse(
        @Schema(description = "Doctor being booked.", requiredMode = Schema.RequiredMode.REQUIRED)
        DoctorSummaryResponse doctor,
        @Schema(description = "Slot being booked.", requiredMode = Schema.RequiredMode.REQUIRED)
        SlotTimeResponse slot,
        @Schema(description = "Concrete delivery mode of the booking.", example = "VIRTUAL",
                allowableValues = {"IN_PERSON", "VIRTUAL"},
                requiredMode = Schema.RequiredMode.REQUIRED)
        ConsultationType sessionType,
        @Schema(description = "How the patient attends: clinic address or join-link availability.",
                requiredMode = Schema.RequiredMode.REQUIRED)
        AttendanceResponse attendance,
        @Schema(description = "Whether a shared assessment would be attached to the booking.",
                example = "false", requiredMode = Schema.RequiredMode.REQUIRED)
        boolean assessmentShared,
        @Schema(description = "Lead time of the appointment reminder, in minutes before the "
                + "appointment.", example = "60", requiredMode = Schema.RequiredMode.REQUIRED)
        int reminderLeadTimeMinutes,
        @Schema(description = "Consultation fee snapshot for this booking, in whole Toman (IRT).",
                example = "400000", requiredMode = Schema.RequiredMode.REQUIRED)
        BigDecimal priceAmount,
        @Schema(description = "Currency of the price snapshot; always `IRT` (Toman).",
                example = "IRT", requiredMode = Schema.RequiredMode.REQUIRED)
        String priceCurrency,
        @Schema(description = "Minutes allowed to pay after booking before the payment hold "
                + "expires.", example = "15", requiredMode = Schema.RequiredMode.REQUIRED)
        int paymentTimeoutMinutes) {
}
