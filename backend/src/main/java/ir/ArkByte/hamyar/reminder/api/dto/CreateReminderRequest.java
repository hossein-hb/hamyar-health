package ir.ArkByte.hamyar.reminder.api.dto;

import java.time.Instant;

import io.swagger.v3.oas.annotations.media.Schema;
import ir.ArkByte.hamyar.reminder.domain.ReminderType;
import jakarta.validation.constraints.Future;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * Body of POST /reminders (API 2.2.1). The API allows a 200 character title but the
 * {@code reminders.title} column is 150, so the database limit wins.
 */
@Schema(description = "Body of `POST /reminders`.")
public record CreateReminderRequest(
        @Schema(description = "Short title of the reminder.", example = "ناشتا بودن قبل از آزمایش",
                maxLength = 150, requiredMode = Schema.RequiredMode.REQUIRED)
        @NotBlank @Size(max = 150) String title,
        @Schema(description = "Optional detail shown with the reminder.",
                example = "از ساعت ۱۰ شب به بعد چیزی نخورید", maxLength = 2000,
                requiredMode = Schema.RequiredMode.NOT_REQUIRED)
        @Size(max = 2000) String description,
        @Schema(description = "When the reminder fires (ISO-8601 instant); must be in the future.",
                example = "2026-11-09T06:30:00Z", format = "date-time",
                requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull @Future Instant remindAt,
        @Schema(description = "`APPOINTMENT` for a doctor visit or `PREPARATION` for what to do "
                + "before a visit or a test.", example = "PREPARATION", allowableValues = {
                "APPOINTMENT", "PREPARATION"}, requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull ReminderType type) {
}
