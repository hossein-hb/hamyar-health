package ir.ArkByte.hamyar.reminder.api.dto;

import java.time.LocalDate;
import java.util.List;

import io.swagger.v3.oas.annotations.media.Schema;
import ir.ArkByte.hamyar.appointment.api.dto.AppointmentSummaryResponse;

/** "My schedule" for one day (API 2.3.1): that day's reminder occurrences and appointments. */
@Schema(description = "\"My schedule\" for one local day: its reminder occurrences and its "
        + "appointments.")
public record ScheduleResponse(
        @Schema(description = "The day the schedule describes.", example = "2026-11-09",
                format = "date", requiredMode = Schema.RequiredMode.REQUIRED)
        LocalDate date,
        @Schema(description = "Reminders due on that day, ordered by time.",
                requiredMode = Schema.RequiredMode.REQUIRED)
        List<ReminderOccurrenceResponse> reminders,
        @Schema(description = "That day's appointments that are not cancelled.",
                requiredMode = Schema.RequiredMode.REQUIRED)
        List<AppointmentSummaryResponse> appointments) {
}
