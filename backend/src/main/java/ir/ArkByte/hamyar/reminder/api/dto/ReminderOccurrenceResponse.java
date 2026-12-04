package ir.ArkByte.hamyar.reminder.api.dto;

import java.time.Instant;

import io.swagger.v3.oas.annotations.media.Schema;
import ir.ArkByte.hamyar.reminder.domain.ReminderStatus;
import ir.ArkByte.hamyar.reminder.domain.ReminderType;

/** One occurrence of a reminder for a given day (API 2.2.3, 2.3.1). */
@Schema(description = "One reminder occurrence of a given day, as shown on the home page.")
public record ReminderOccurrenceResponse(
        @Schema(description = "Id of the reminder, used for the action endpoints.", example = "11",
                requiredMode = Schema.RequiredMode.REQUIRED)
        Long reminderId,
        @Schema(description = "Short title of the reminder.", example = "یادآوری نوبت دکتر مریم احمدی",
                requiredMode = Schema.RequiredMode.REQUIRED)
        String title,
        @Schema(description = "Kind of reminder; only `APPOINTMENT` exists.", example = "APPOINTMENT",
                allowableValues = {"APPOINTMENT"}, requiredMode = Schema.RequiredMode.REQUIRED)
        ReminderType type,
        @Schema(description = "Instant of the occurrence (ISO-8601, UTC).",
                example = "2026-11-09T06:30:00Z", format = "date-time",
                requiredMode = Schema.RequiredMode.REQUIRED)
        Instant time,
        @Schema(description = "Current lifecycle state.", example = "CONFIRMED", allowableValues = {
                "CONFIRMED", "COMPLETED", "CANCELLED", "DISMISSED"},
                requiredMode = Schema.RequiredMode.REQUIRED)
        ReminderStatus status,
        @Schema(description = "Computed: the occurrence time has passed and it is still due.",
                example = "false", requiredMode = Schema.RequiredMode.REQUIRED)
        boolean overdue,
        @Schema(description = "Start of the appointment behind the reminder (ISO-8601, UTC).",
                example = "2026-11-09T07:30:00Z", format = "date-time",
                requiredMode = Schema.RequiredMode.REQUIRED)
        Instant appointmentStartAt,
        @Schema(description = "Effective lead time in minutes: the reminder's own value, or the "
                + "user's preference when it has none.", example = "60",
                requiredMode = Schema.RequiredMode.REQUIRED)
        int leadTimeMinutes,
        @Schema(description = "`true` when the user chose this reminder's own lead time.",
                example = "false", requiredMode = Schema.RequiredMode.REQUIRED)
        boolean leadTimeCustomized) {
}
