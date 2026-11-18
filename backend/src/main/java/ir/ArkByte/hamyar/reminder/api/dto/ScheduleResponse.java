package ir.ArkByte.hamyar.reminder.api.dto;

import java.time.LocalDate;
import java.util.List;

import ir.ArkByte.hamyar.appointment.api.dto.AppointmentSummaryResponse;

/** "My schedule" for one day (API 2.3.1): that day's reminder occurrences and appointments. */
public record ScheduleResponse(
        LocalDate date,
        List<ReminderOccurrenceResponse> reminders,
        List<AppointmentSummaryResponse> appointments) {
}
