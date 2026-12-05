package ir.ArkByte.hamyar.reminder.api.dto;

import java.time.Instant;

import io.swagger.v3.oas.annotations.media.Schema;
import ir.ArkByte.hamyar.reminder.domain.ReminderSource;
import ir.ArkByte.hamyar.reminder.domain.ReminderStatus;
import ir.ArkByte.hamyar.reminder.domain.ReminderType;

/** One reminder of the user, including appointment reminders (API 2.2). */
@Schema(description = "One reminder of the user, including the appointment reminders the booking "
        + "flow creates.")
public record ReminderResponse(
        @Schema(description = "Reminder id.", example = "11", requiredMode = Schema.RequiredMode.REQUIRED)
        Long id,
        @Schema(description = "Short title.", example = "ناشتا بودن قبل از آزمایش",
                requiredMode = Schema.RequiredMode.REQUIRED)
        String title,
        @Schema(description = "Optional detail.", example = "از ساعت ۱۰ شب به بعد چیزی نخورید",
                requiredMode = Schema.RequiredMode.NOT_REQUIRED)
        String description,
        @Schema(description = "When the reminder fires (ISO-8601, UTC).",
                example = "2026-11-09T06:30:00Z", format = "date-time",
                requiredMode = Schema.RequiredMode.REQUIRED)
        Instant remindAt,
        @Schema(description = "`APPOINTMENT` or `PREPARATION`.", example = "PREPARATION",
                allowableValues = {"APPOINTMENT", "PREPARATION"},
                requiredMode = Schema.RequiredMode.REQUIRED)
        ReminderType type,
        @Schema(description = "Lifecycle state.", example = "CONFIRMED", allowableValues = {
                "DRAFT", "CONFIRMED", "COMPLETED", "CANCELLED", "REJECTED"},
                requiredMode = Schema.RequiredMode.REQUIRED)
        ReminderStatus status,
        @Schema(description = "Where the reminder came from: the user, the AI parser or a booking.",
                example = "USER", allowableValues = {"USER", "AI_PARSED", "APPOINTMENT"},
                requiredMode = Schema.RequiredMode.REQUIRED)
        ReminderSource source,
        @Schema(description = "Id of the appointment the reminder belongs to, or null.",
                example = "501", requiredMode = Schema.RequiredMode.NOT_REQUIRED)
        Long appointmentId,
        @Schema(description = "Computed: `remindAt` is in the past while the reminder is still "
                + "`CONFIRMED`.", example = "false", requiredMode = Schema.RequiredMode.REQUIRED)
        boolean overdue,
        @Schema(description = "When the reminder was created.", example = "2026-11-06T09:12:00Z",
                format = "date-time", requiredMode = Schema.RequiredMode.REQUIRED)
        Instant createdAt,
        @Schema(description = "When the reminder was last changed.",
                example = "2026-11-06T09:12:00Z", format = "date-time",
                requiredMode = Schema.RequiredMode.REQUIRED)
        Instant updatedAt) {
}
