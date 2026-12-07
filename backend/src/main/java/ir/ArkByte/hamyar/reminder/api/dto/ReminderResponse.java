package ir.ArkByte.hamyar.reminder.api.dto;

import java.time.Instant;

import io.swagger.v3.oas.annotations.media.Schema;
import ir.ArkByte.hamyar.reminder.domain.ReminderStatus;
import ir.ArkByte.hamyar.reminder.domain.ReminderType;

/** One appointment reminder of the user. */
@Schema(description = "One reminder of the user. Every reminder belongs to a doctor appointment and "
        + "is created, re-timed and cancelled by the booking flow.")
public record ReminderResponse(
        @Schema(description = "Reminder id.", example = "11", requiredMode = Schema.RequiredMode.REQUIRED)
        Long id,
        @Schema(description = "Short title.", example = "یادآوری نوبت دکتر مریم احمدی",
                requiredMode = Schema.RequiredMode.REQUIRED)
        String title,
        @Schema(description = "Optional detail.", example = "از ساعت ۱۰ شب به بعد چیزی نخورید",
                requiredMode = Schema.RequiredMode.NOT_REQUIRED)
        String description,
        @Schema(description = "When the reminder fires (ISO-8601, UTC).",
                example = "2026-11-09T06:30:00Z", format = "date-time",
                requiredMode = Schema.RequiredMode.REQUIRED)
        Instant remindAt,
        @Schema(description = "Kind of reminder; only `APPOINTMENT` exists.", example = "APPOINTMENT",
                allowableValues = {"APPOINTMENT"}, requiredMode = Schema.RequiredMode.REQUIRED)
        ReminderType type,
        @Schema(description = "Lifecycle state. `CANCELLED` is set by the system (cancelled "
                + "appointment or a passed time), `DISMISSED` by the user.",
                example = "CONFIRMED", allowableValues = {
                "CONFIRMED", "COMPLETED", "CANCELLED", "DISMISSED"},
                requiredMode = Schema.RequiredMode.REQUIRED)
        ReminderStatus status,
        @Schema(description = "Id of the appointment the reminder belongs to.", example = "501",
                requiredMode = Schema.RequiredMode.REQUIRED)
        Long appointmentId,
        @Schema(description = "Start of that appointment (ISO-8601, UTC).",
                example = "2026-11-09T07:30:00Z", format = "date-time",
                requiredMode = Schema.RequiredMode.REQUIRED)
        Instant appointmentStartAt,
        @Schema(description = "Effective lead time in minutes: the reminder's own value, or the "
                + "user's preference when it has none.", example = "60",
                requiredMode = Schema.RequiredMode.REQUIRED)
        int leadTimeMinutes,
        @Schema(description = "`true` when the user chose this reminder's own lead time instead of "
                + "following the account preference.", example = "false",
                requiredMode = Schema.RequiredMode.REQUIRED)
        boolean leadTimeCustomized,
        @Schema(description = "The user's switch: an inactive reminder never sends a message.",
                example = "true", requiredMode = Schema.RequiredMode.REQUIRED)
        boolean active,
        @Schema(description = "Hours of the offset before the appointment; with `remindBeforeMinutes` "
                + "it equals `leadTimeMinutes`.", example = "1",
                requiredMode = Schema.RequiredMode.REQUIRED)
        int remindBeforeHours,
        @Schema(description = "Minute part of the offset (0…59).", example = "20",
                requiredMode = Schema.RequiredMode.REQUIRED)
        int remindBeforeMinutes,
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
