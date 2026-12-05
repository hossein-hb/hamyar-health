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
        @Schema(description = "Short title of the reminder.", example = "ناشتا بودن قبل از آزمایش",
                requiredMode = Schema.RequiredMode.REQUIRED)
        String title,
        @Schema(description = "`APPOINTMENT` or `PREPARATION`.", example = "PREPARATION",
                allowableValues = {"APPOINTMENT", "PREPARATION"},
                requiredMode = Schema.RequiredMode.REQUIRED)
        ReminderType type,
        @Schema(description = "Instant of the occurrence (ISO-8601, UTC).",
                example = "2026-11-09T06:30:00Z", format = "date-time",
                requiredMode = Schema.RequiredMode.REQUIRED)
        Instant time,
        @Schema(description = "Current lifecycle state.", example = "CONFIRMED",
                requiredMode = Schema.RequiredMode.REQUIRED)
        ReminderStatus status,
        @Schema(description = "Computed: the occurrence time has passed and it is still due.",
                example = "false", requiredMode = Schema.RequiredMode.REQUIRED)
        boolean overdue) {
}
