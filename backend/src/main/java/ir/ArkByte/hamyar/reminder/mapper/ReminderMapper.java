package ir.ArkByte.hamyar.reminder.mapper;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

import org.springframework.stereotype.Component;

import ir.ArkByte.hamyar.appointment.api.dto.AppointmentSummaryResponse;
import ir.ArkByte.hamyar.reminder.api.dto.ReminderOccurrenceResponse;
import ir.ArkByte.hamyar.reminder.api.dto.ReminderResponse;
import ir.ArkByte.hamyar.reminder.api.dto.ScheduleResponse;
import ir.ArkByte.hamyar.reminder.domain.Reminder;
import ir.ArkByte.hamyar.reminder.domain.ReminderStatus;

/**
 * Stateless mappings of {@link Reminder}.
 *
 * <p>Computed values are explicit parameters: {@code now} decides the overdue flag (remindAt in the
 * past and status CONFIRMED), {@code defaultLeadTimeMinutes} is the user's own lead time and decides
 * the effective lead time of a reminder without its own value. The occurrence time of a reminder is
 * its stored {@code remindAt}, and the hours + minutes pair is always that effective lead time
 * split, so the three fields can never disagree.</p>
 *
 * <p>Requires fetched: {@code reminder.appointment}.
 */
@Component
public class ReminderMapper {

    /** Full reminder projection. */
    public ReminderResponse toResponse(Reminder reminder, Instant now, int defaultLeadTimeMinutes) {
        int leadTime = leadTimeMinutes(reminder, defaultLeadTimeMinutes);
        return new ReminderResponse(
                reminder.getId(),
                reminder.getTitle(),
                reminder.getDescription(),
                reminder.getRemindAt(),
                reminder.getReminderType(),
                reminder.getStatus(),
                appointmentId(reminder),
                appointmentStartAt(reminder),
                leadTime,
                isLeadTimeCustomized(reminder),
                reminder.isActive(),
                leadTime / 60,
                leadTime % 60,
                isOverdue(reminder, now),
                reminder.getCreatedAt(),
                reminder.getUpdatedAt());
    }

    /**
     * One occurrence of a reminder.
     *
     * @param occurrenceTime the occurrence computed by the service, not the stored next remindAt
     * @param now            the reference instant for the overdue flag
     */
    public ReminderOccurrenceResponse toOccurrence(Reminder reminder, Instant occurrenceTime,
                                                   Instant now, int defaultLeadTimeMinutes) {
        boolean overdue = occurrenceTime != null && occurrenceTime.isBefore(now)
                && reminder.getStatus() == ReminderStatus.CONFIRMED;
        return new ReminderOccurrenceResponse(
                reminder.getId(),
                reminder.getTitle(),
                reminder.getReminderType(),
                occurrenceTime,
                reminder.getStatus(),
                overdue,
                appointmentStartAt(reminder),
                leadTimeMinutes(reminder, defaultLeadTimeMinutes),
                isLeadTimeCustomized(reminder));
    }

    /**
     * Builds the daily schedule. The service supplies already mapped occurrences and appointment
     * summaries, so this mapper never dereferences appointments.
     */
    public ScheduleResponse toSchedule(LocalDate date, List<ReminderOccurrenceResponse> reminders,
                                       List<AppointmentSummaryResponse> appointments) {
        return new ScheduleResponse(date, reminders, appointments);
    }

    private static boolean isOverdue(Reminder reminder, Instant now) {
        return reminder.getRemindAt() != null
                && reminder.getRemindAt().isBefore(now)
                && reminder.getStatus() == ReminderStatus.CONFIRMED;
    }

    private static Long appointmentId(Reminder reminder) {
        return reminder.getAppointment() == null ? null : reminder.getAppointment().getId();
    }

    private static Instant appointmentStartAt(Reminder reminder) {
        return reminder.getAppointment() == null ? null : reminder.getAppointment().getStartAt();
    }

    private static int leadTimeMinutes(Reminder reminder, int defaultLeadTimeMinutes) {
        Integer custom = reminder.getLeadTimeMinutes();
        return custom != null ? custom : defaultLeadTimeMinutes;
    }

    private static boolean isLeadTimeCustomized(Reminder reminder) {
        return reminder.getLeadTimeMinutes() != null;
    }
}
