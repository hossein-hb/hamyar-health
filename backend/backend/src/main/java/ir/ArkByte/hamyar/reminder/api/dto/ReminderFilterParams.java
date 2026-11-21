package ir.ArkByte.hamyar.reminder.api.dto;

import java.time.Instant;

import com.fasterxml.jackson.annotation.JsonIgnore;
import ir.ArkByte.hamyar.reminder.domain.ReminderStatus;
import ir.ArkByte.hamyar.reminder.domain.ReminderType;
import jakarta.validation.constraints.AssertTrue;

/** Query parameters of GET /reminders (API 2.2.2). Pagination comes from the shared Pageable. */
public record ReminderFilterParams(
        ReminderStatus status,
        ReminderType type,
        Instant from,
        Instant to) {

    /** An inverted window is a client error, not an empty result (422 VAL-010). */
    @AssertTrue(message = "from must not be after to")
    @JsonIgnore
    public boolean isRangeOrdered() {
        return from == null || to == null || !from.isAfter(to);
    }
}
