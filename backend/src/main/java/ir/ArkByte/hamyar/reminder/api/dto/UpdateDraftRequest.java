package ir.ArkByte.hamyar.reminder.api.dto;

import java.time.Instant;

import io.swagger.v3.oas.annotations.media.Schema;
import ir.ArkByte.hamyar.reminder.domain.ReminderType;
import jakarta.validation.constraints.Future;
import jakarta.validation.constraints.Size;

/** Body of PUT /drafts/{id} (API 3.2.4). Null means unchanged. */
@Schema(description = "Body of `PUT /drafts/{id}`. Every field is optional and `null` means "
        + "\"leave unchanged\".")
public record UpdateDraftRequest(
        @Schema(description = "Corrected title.", example = "ناشتا بودن قبل از آزمایش",
                maxLength = 150, requiredMode = Schema.RequiredMode.NOT_REQUIRED)
        @Size(max = 150) String title,
        @Schema(description = "Corrected instant; it must be in the future.",
                example = "2026-11-09T06:30:00Z", format = "date-time",
                requiredMode = Schema.RequiredMode.NOT_REQUIRED)
        @Future         Instant remindAt,
        @Schema(description = "Corrected type.", example = "PREPARATION", allowableValues = {
                "APPOINTMENT", "PREPARATION"}, requiredMode = Schema.RequiredMode.NOT_REQUIRED)
        ReminderType type) {
}
