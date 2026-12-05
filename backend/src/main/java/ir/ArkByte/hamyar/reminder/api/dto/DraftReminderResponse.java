package ir.ArkByte.hamyar.reminder.api.dto;

import java.time.Instant;

import io.swagger.v3.oas.annotations.media.Schema;
import ir.ArkByte.hamyar.reminder.domain.ReminderSource;
import ir.ArkByte.hamyar.reminder.domain.ReminderStatus;
import ir.ArkByte.hamyar.reminder.domain.ReminderType;

/** Parsed but unconfirmed reminder draft (API 3.2.1, 3.2.3). */
@Schema(description = "Parsed but unconfirmed reminder draft: the same row as a reminder, plus the "
        + "original input and the confirmation flag.")
public record DraftReminderResponse(
        @Schema(description = "Draft id.", example = "41", requiredMode = Schema.RequiredMode.REQUIRED)
        Long id,
        @Schema(description = "Title the parser extracted, if any.",
                example = "ناشتا بودن قبل از آزمایش", requiredMode = Schema.RequiredMode.NOT_REQUIRED)
        String title,
        @Schema(description = "Description the parser extracted, if any.",
                requiredMode = Schema.RequiredMode.NOT_REQUIRED)
        String description,
        @Schema(description = "Instant the parser extracted; null when it could not find one, and "
                + "confirmation then fails until it is supplied.",
                example = "2026-11-09T06:30:00Z", format = "date-time",
                requiredMode = Schema.RequiredMode.NOT_REQUIRED)
        Instant remindAt,
        @Schema(description = "`APPOINTMENT` or `PREPARATION`.", example = "PREPARATION",
                allowableValues = {"APPOINTMENT", "PREPARATION"},
                requiredMode = Schema.RequiredMode.NOT_REQUIRED)
        ReminderType type,
        @Schema(description = "Always `DRAFT` until the draft is confirmed or rejected.",
                example = "DRAFT", allowableValues = {"DRAFT", "CONFIRMED", "REJECTED"},
                requiredMode = Schema.RequiredMode.REQUIRED)
        ReminderStatus status,
        @Schema(description = "Always `AI_PARSED` for a draft.", example = "AI_PARSED",
                allowableValues = {"AI_PARSED"}, requiredMode = Schema.RequiredMode.REQUIRED)
        ReminderSource source,
        @Schema(description = "Id of a linked appointment, or null.",
                requiredMode = Schema.RequiredMode.NOT_REQUIRED)
        Long appointmentId,
        @Schema(description = "Computed: the draft's instant is already in the past.",
                example = "false", requiredMode = Schema.RequiredMode.REQUIRED)
        boolean overdue,
        @Schema(description = "When the draft was created.", example = "2026-11-06T09:12:00Z",
                format = "date-time", requiredMode = Schema.RequiredMode.REQUIRED)
        Instant createdAt,
        @Schema(description = "When the draft was last changed.",
                example = "2026-11-06T09:12:00Z", format = "date-time",
                requiredMode = Schema.RequiredMode.REQUIRED)
        Instant updatedAt,
        @Schema(description = "The input the draft was parsed from.",
                example = "فردا ساعت ۸ صبح ناشتا باشم برای آزمایش خون",
                requiredMode = Schema.RequiredMode.REQUIRED)
        String originalText,
        @Schema(description = "Whether the user still has to confirm the draft; always true while "
                + "it is a draft.", example = "true", requiredMode = Schema.RequiredMode.REQUIRED)
        boolean needsConfirmation) {
}
