package ir.ArkByte.hamyar.appointment.api.dto;

import java.time.Instant;

import io.swagger.v3.oas.annotations.media.Schema;
import ir.ArkByte.hamyar.appointment.domain.AppointmentStatus;
import ir.ArkByte.hamyar.appointment.domain.ConsultationType;

/**
 * Attendance details of one appointment returned only to its two parties (API 3.5.9).
 * {@code joinUrl} is null for in-person visits, outside the availability window, and when JaaS is
 * disabled; {@code meeting} carries the JaaS room and token for active virtual visits inside the
 * window when JaaS is enabled, and is null when JaaS is disabled.
 */
@Schema(description = "Attendance details of one appointment, returned only to its two parties. "
        + "`joinUrl` is null for in-person visits, outside the availability window, and when JaaS "
        + "is disabled; `meeting` carries the JaaS room and token for virtual visits when JaaS is "
        + "enabled.")
public record SessionInfoResponse(
        @Schema(description = "Concrete delivery mode.", example = "VIRTUAL",
                allowableValues = {"IN_PERSON", "VIRTUAL"},
                requiredMode = Schema.RequiredMode.REQUIRED)
        ConsultationType sessionType,
        @Schema(description = "Clinic address for `IN_PERSON`; null for `VIRTUAL`.",
                example = "تهران، خیابان ولیعصر، پلاک ۱۰",
                requiredMode = Schema.RequiredMode.NOT_REQUIRED)
        String locationAddress,
        @Schema(description = "Video join URL for `VIRTUAL` inside the availability window when "
                + "JaaS is enabled; null otherwise.", example = "https://8x8.vc/hamyar-501",
                format = "uri", requiredMode = Schema.RequiredMode.NOT_REQUIRED)
        String joinUrl,
        @Schema(description = "JaaS meeting data of a `VIRTUAL` visit inside the availability "
                + "window when JaaS is enabled; null for in-person visits or disabled JaaS.",
                requiredMode = Schema.RequiredMode.NOT_REQUIRED)
        SessionMeetingResponse meeting,
        @Schema(description = "Start of the appointment (ISO-8601, UTC).",
                example = "2026-11-12T08:00:00Z", format = "date-time",
                requiredMode = Schema.RequiredMode.REQUIRED)
        Instant startAt,
        @Schema(description = "End of the appointment (ISO-8601, UTC).",
                example = "2026-11-12T08:30:00Z", format = "date-time",
                requiredMode = Schema.RequiredMode.REQUIRED)
        Instant endAt,
        @Schema(description = "Lifecycle state.", example = "CONFIRMED",
                allowableValues = {"PENDING", "CONFIRMED", "CANCELLED", "COMPLETED", "PENDING_PAYMENT", "EXPIRED"},
                requiredMode = Schema.RequiredMode.REQUIRED)
        AppointmentStatus status) {
}
