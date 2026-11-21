package ir.ArkByte.hamyar.reminder.mapper;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

import org.springframework.stereotype.Component;

import ir.ArkByte.hamyar.appointment.api.dto.AppointmentSummaryResponse;
import ir.ArkByte.hamyar.reminder.api.dto.CreateReminderRequest;
import ir.ArkByte.hamyar.reminder.api.dto.DraftReminderResponse;
import ir.ArkByte.hamyar.reminder.api.dto.ReminderOccurrenceResponse;
import ir.ArkByte.hamyar.reminder.api.dto.ReminderResponse;
import ir.ArkByte.hamyar.reminder.api.dto.ScheduleResponse;
import ir.ArkByte.hamyar.reminder.api.dto.UpdateDraftRequest;
import ir.ArkByte.hamyar.reminder.api.dto.UpdateReminderRequest;
import ir.ArkByte.hamyar.reminder.api.dto.VoiceDraftResponse;
import ir.ArkByte.hamyar.reminder.domain.Reminder;
import ir.ArkByte.hamyar.reminder.domain.ReminderSource;
import ir.ArkByte.hamyar.reminder.domain.ReminderStatus;
import ir.ArkByte.hamyar.user.domain.User;

/**
 * Stateless mappings of {@link Reminder}.
 *
 * <p>Computed values are explicit parameters: {@code now} decides the overdue flag (remindAt in
 * the past and status CONFIRMED) and the occurrence time of a repeating reminder is computed by
 * the service from remindAt and repeatRule (ERD D32).
 *
 * <p>Requires fetched: {@code reminder.appointment} when the reminder belongs to an appointment.
 */
@Component
public class ReminderMapper {

    /** Full reminder projection. */
    public ReminderResponse toResponse(Reminder reminder, Instant now) {
        return new ReminderResponse(
                reminder.getId(),
                reminder.getTitle(),
                reminder.getDescription(),
                reminder.getRemindAt(),
                reminder.getReminderType(),
                reminder.getRepeatRule(),
                reminder.getStatus(),
                reminder.getSource(),
                reminder.isNotifyFamily(),
                appointmentId(reminder),
                isOverdue(reminder, now),
                reminder.getCreatedAt(),
                reminder.getUpdatedAt());
    }

    /** Builds a user-created reminder; title and owner are mandatory entity fields. */
    public Reminder toNewReminder(CreateReminderRequest request, User user) {
        Reminder reminder = new Reminder(user, request.title());
        reminder.setDescription(request.description());
        reminder.setRemindAt(request.remindAt());
        reminder.setReminderType(request.type());
        reminder.setRepeatRule(request.repeatRule());
        reminder.setNotifyFamily(request.notifyFamily());
        reminder.setSource(ReminderSource.USER);
        reminder.setStatus(ReminderStatus.CONFIRMED);
        return reminder;
    }

    /** Applies a whole-object reminder update; status, source and appointment link stay unchanged. */
    public void applyUpdate(Reminder reminder, UpdateReminderRequest request) {
        reminder.setTitle(request.title());
        reminder.setDescription(request.description());
        reminder.setRemindAt(request.remindAt());
        reminder.setReminderType(request.type());
        reminder.setRepeatRule(request.repeatRule());
        reminder.setNotifyFamily(request.notifyFamily());
    }

    /** Draft projection: the reminder fields plus the original text and a confirmation flag. */
    public DraftReminderResponse toDraftResponse(Reminder reminder, Instant now) {
        return new DraftReminderResponse(
                reminder.getId(),
                reminder.getTitle(),
                reminder.getDescription(),
                reminder.getRemindAt(),
                reminder.getReminderType(),
                reminder.getRepeatRule(),
                reminder.getStatus(),
                reminder.getSource(),
                reminder.isNotifyFamily(),
                appointmentId(reminder),
                isOverdue(reminder, now),
                reminder.getCreatedAt(),
                reminder.getUpdatedAt(),
                reminder.getOriginalText(),
                reminder.getStatus() == ReminderStatus.DRAFT);
    }

    /** Pairs a speech-to-text transcript with the draft it produced (API 3.2.2). */
    public VoiceDraftResponse toVoiceDraft(String transcript, Reminder draft, Instant now) {
        return new VoiceDraftResponse(transcript, toDraftResponse(draft, now));
    }

    /** Applies a partial draft edit; null components leave the current value unchanged. */
    public void applyDraftUpdate(Reminder reminder, UpdateDraftRequest request) {
        if (request.title() != null) {
            reminder.setTitle(request.title());
        }
        if (request.remindAt() != null) {
            reminder.setRemindAt(request.remindAt());
        }
        if (request.type() != null) {
            reminder.setReminderType(request.type());
        }
        if (request.repeatRule() != null) {
            reminder.setRepeatRule(request.repeatRule());
        }
        if (request.notifyFamily() != null) {
            reminder.setNotifyFamily(request.notifyFamily());
        }
    }

    /**
     * One occurrence of a repeating reminder.
     *
     * @param occurrenceTime the occurrence computed by the service, not the stored next remindAt
     * @param now            the reference instant for the overdue flag
     */
    public ReminderOccurrenceResponse toOccurrence(Reminder reminder, Instant occurrenceTime,
                                                   Instant now) {
        boolean overdue = occurrenceTime != null && occurrenceTime.isBefore(now)
                && reminder.getStatus() == ReminderStatus.CONFIRMED;
        return new ReminderOccurrenceResponse(
                reminder.getId(),
                reminder.getTitle(),
                reminder.getReminderType(),
                occurrenceTime,
                reminder.getStatus(),
                reminder.isNotifyFamily(),
                overdue);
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
}
