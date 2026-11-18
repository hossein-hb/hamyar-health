package ir.ArkByte.hamyar.reminder.api.dto;

import java.time.Instant;

import ir.ArkByte.hamyar.reminder.domain.RepeatRule;
import ir.ArkByte.hamyar.reminder.domain.ReminderType;
import jakarta.validation.constraints.Future;
import jakarta.validation.constraints.Size;

/** Body of PUT /drafts/{id} (API 3.2.4). Null means unchanged. */
public record UpdateDraftRequest(
        @Size(max = 150) String title,
        @Future Instant remindAt,
        ReminderType type,
        RepeatRule repeatRule,
        Boolean notifyFamily) {
}
