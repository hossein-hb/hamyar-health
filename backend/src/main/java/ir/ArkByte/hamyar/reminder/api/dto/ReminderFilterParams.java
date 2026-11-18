package ir.ArkByte.hamyar.reminder.api.dto;

import java.time.Instant;

import ir.ArkByte.hamyar.reminder.domain.ReminderStatus;
import ir.ArkByte.hamyar.reminder.domain.ReminderType;

/** Query parameters of GET /reminders (API 2.2.2). Pagination comes from the shared Pageable. */
public record ReminderFilterParams(
        ReminderStatus status,
        ReminderType type,
        Instant from,
        Instant to) {
}
