package ir.ArkByte.hamyar.reminder.api.dto;

import java.time.Instant;

import com.fasterxml.jackson.annotation.JsonIgnore;
import io.swagger.v3.oas.annotations.media.Schema;
import ir.ArkByte.hamyar.reminder.domain.ReminderStatus;
import ir.ArkByte.hamyar.reminder.domain.ReminderType;
import jakarta.validation.constraints.AssertTrue;

/** Query parameters of GET /reminders (API 2.2.2). Pagination comes from the shared Pageable. */
@Schema(description = "Query parameters of `GET /reminders`. Pagination comes from the shared "
        + "`page`/`size`/`sort` parameters.")
public record ReminderFilterParams(
        @Schema(description = "Only reminders in this lifecycle state.", example = "CONFIRMED",
                allowableValues = {"DRAFT", "CONFIRMED", "COMPLETED", "CANCELLED", "REJECTED"},
                requiredMode = Schema.RequiredMode.NOT_REQUIRED)
        ReminderStatus status,
        @Schema(description = "Only reminders of this kind.", example = "PREPARATION",
                allowableValues = {"APPOINTMENT", "PREPARATION"},
                requiredMode = Schema.RequiredMode.NOT_REQUIRED)
        ReminderType type,
        @Schema(description = "Only reminders at or after this instant (ISO-8601).",
                example = "2026-11-01T00:00:00Z", format = "date-time",
                requiredMode = Schema.RequiredMode.NOT_REQUIRED)
        Instant from,
        @Schema(description = "Only reminders before this instant (ISO-8601); it must not be "
                + "before `from`.", example = "2026-11-30T23:59:59Z", format = "date-time",
                requiredMode = Schema.RequiredMode.NOT_REQUIRED)
        Instant to) {

    /** An inverted window is a client error, not an empty result (422 VAL-010). */
    @AssertTrue(message = "from must not be after to")
    @JsonIgnore
    public boolean isRangeOrdered() {
        return from == null || to == null || !from.isAfter(to);
    }
}
