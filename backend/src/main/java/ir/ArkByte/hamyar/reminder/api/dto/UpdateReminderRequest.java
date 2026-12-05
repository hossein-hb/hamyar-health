package ir.ArkByte.hamyar.reminder.api.dto;

import java.time.Instant;

import io.swagger.v3.oas.annotations.media.Schema;
import ir.ArkByte.hamyar.reminder.domain.ReminderType;
import jakarta.validation.constraints.Future;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** Body of PUT /reminders/{id} (API 2.2.5). A whole-object replacement of the editable fields. */
@Schema(description = "Body of `PUT /reminders/{id}`: a whole-object replacement of the editable "
        + "fields.")
public record UpdateReminderRequest(
        @Schema(description = "Short title of the reminder.", example = "ناشتا بودن قبل از آزمایش",
                maxLength = 150, requiredMode = Schema.RequiredMode.REQUIRED)
        @NotBlank @Size(max = 150) String title,
        @Schema(description = "Optional detail; null clears it.",
                example = "از ساعت ۱۰ شب به بعد چیزی نخورید", maxLength = 2000,
                requiredMode = Schema.RequiredMode.NOT_REQUIRED)
        @Size(max = 2000) String description,
        @Schema(description = "New instant of the reminder; must be in the future.",
                example = "2026-11-10T06:30:00Z", format = "date-time",
                requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull @Future Instant remindAt,
        @Schema(description = "`APPOINTMENT` or `PREPARATION`.", example = "PREPARATION",
                allowableValues = {"APPOINTMENT", "PREPARATION"},
                requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull ReminderType type) {
}
