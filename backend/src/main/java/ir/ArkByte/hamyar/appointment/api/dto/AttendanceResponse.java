package ir.ArkByte.hamyar.appointment.api.dto;

import java.time.Instant;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * Attendance data of a booking preview (API 3.5.1): video visits carry the moment the join link
 * becomes available, in-person visits carry the clinic address.
 */
@Schema(description = "How the patient attends: video visits carry the moment the join link "
        + "becomes available, in-person visits carry the clinic address.")
public record AttendanceResponse(
        @Schema(description = "Attendance method.", example = "VIDEO",
                allowableValues = {"VIDEO", "IN_PERSON"},
                requiredMode = Schema.RequiredMode.REQUIRED)
        AttendanceMethod method,
        @Schema(description = "Clinic address for `IN_PERSON`; null for `VIDEO`.",
                example = "تهران، خیابان ولیعصر، پلاک ۱۰",
                requiredMode = Schema.RequiredMode.NOT_REQUIRED)
        String locationAddress,
        @Schema(description = "Moment the join link becomes visible for `VIDEO`; null for "
                + "`IN_PERSON`.", example = "2026-11-12T07:45:00Z", format = "date-time",
                requiredMode = Schema.RequiredMode.NOT_REQUIRED)
        Instant joinUrlAvailableFrom) {
}
