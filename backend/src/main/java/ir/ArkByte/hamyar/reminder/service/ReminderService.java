package ir.ArkByte.hamyar.reminder.service;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;

import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import ir.ArkByte.hamyar.appointment.domain.Appointment;
import ir.ArkByte.hamyar.appointment.domain.AppointmentStatus;
import ir.ArkByte.hamyar.appointment.mapper.AppointmentMapper;
import ir.ArkByte.hamyar.appointment.repository.AppointmentRepository;
import ir.ArkByte.hamyar.common.exception.BusinessRuleViolationException;
import ir.ArkByte.hamyar.common.exception.ConflictException;
import ir.ArkByte.hamyar.common.exception.ResourceNotFoundException;
import ir.ArkByte.hamyar.common.mapper.PageMapper;
import ir.ArkByte.hamyar.common.web.PageResponse;
import ir.ArkByte.hamyar.reminder.api.dto.CreateReminderRequest;
import ir.ArkByte.hamyar.reminder.api.dto.ReminderFilterParams;
import ir.ArkByte.hamyar.reminder.api.dto.ReminderOccurrenceResponse;
import ir.ArkByte.hamyar.reminder.api.dto.ReminderResponse;
import ir.ArkByte.hamyar.reminder.api.dto.ScheduleResponse;
import ir.ArkByte.hamyar.reminder.api.dto.SnoozeReminderRequest;
import ir.ArkByte.hamyar.reminder.api.dto.UpdateReminderRequest;
import ir.ArkByte.hamyar.reminder.domain.Reminder;
import ir.ArkByte.hamyar.reminder.domain.ReminderAction;
import ir.ArkByte.hamyar.reminder.domain.ReminderActionType;
import ir.ArkByte.hamyar.reminder.domain.ReminderSource;
import ir.ArkByte.hamyar.reminder.domain.ReminderStatus;
import ir.ArkByte.hamyar.reminder.domain.ReminderType;
import ir.ArkByte.hamyar.reminder.mapper.ReminderMapper;
import ir.ArkByte.hamyar.reminder.repository.ReminderActionRepository;
import ir.ArkByte.hamyar.reminder.repository.ReminderRepository;
import ir.ArkByte.hamyar.user.domain.User;
import ir.ArkByte.hamyar.user.domain.UserPreference;
import ir.ArkByte.hamyar.user.repository.UserPreferenceRepository;
import ir.ArkByte.hamyar.user.repository.UserRepository;

/**
 * Reminder lifecycle (Sprint 2: 2.2.1-2.2.9, 2.3.1; FR-01).
 *
 * <p>Every reminder is one occurrence stored in {@code remindAt}; completing or dismissing it
 * appends a {@code reminder_actions} row, and {@code GET /reminders/today} returns the reminders
 * whose occurrence falls inside the local day. Draft and rejected rows belong to
 * {@link ReminderDraftService} and are never listed here.</p>
 */
@Service
@Transactional(readOnly = true)
public class ReminderService {

    private static final int DEFAULT_SNOOZE_MINUTES = 10;
    private static final int MAX_SCHEDULE_APPOINTMENTS = 100;
    private static final Collection<AppointmentStatus> SCHEDULED_STATUSES =
            List.of(AppointmentStatus.PENDING, AppointmentStatus.CONFIRMED, AppointmentStatus.COMPLETED);

    private final ReminderRepository reminderRepository;
    private final ReminderActionRepository reminderActionRepository;
    private final UserRepository userRepository;
    private final UserPreferenceRepository userPreferenceRepository;
    private final AppointmentRepository appointmentRepository;
    private final ReminderMapper reminderMapper;
    private final AppointmentMapper appointmentMapper;
    private final Clock clock;
    private final ZoneId zone;

    public ReminderService(ReminderRepository reminderRepository,
                           ReminderActionRepository reminderActionRepository,
                           UserRepository userRepository,
                           UserPreferenceRepository userPreferenceRepository,
                           AppointmentRepository appointmentRepository,
                           ReminderMapper reminderMapper, AppointmentMapper appointmentMapper,
                           Clock clock, ZoneId zone) {
        this.reminderRepository = reminderRepository;
        this.reminderActionRepository = reminderActionRepository;
        this.userRepository = userRepository;
        this.userPreferenceRepository = userPreferenceRepository;
        this.appointmentRepository = appointmentRepository;
        this.reminderMapper = reminderMapper;
        this.appointmentMapper = appointmentMapper;
        this.clock = clock;
        this.zone = zone;
    }

    /** Sprint 2: POST /reminders - a confirmed, user-owned reminder. */
    @Transactional
    public ReminderResponse create(Long userId, CreateReminderRequest request) {
        Instant now = clock.instant();
        requireFuture(request.remindAt(), now, "زمان یادآور باید در آینده باشد");
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("کاربر یافت نشد"));
        Reminder reminder = reminderMapper.toNewReminder(request, user);
        // ck_reminders_confirmed_at: a CONFIRMED row always carries confirmed_at.
        reminder.setConfirmedAt(now);
        return reminderMapper.toResponse(reminderRepository.save(reminder), now);
    }

    /** Sprint 2: GET /reminders - drafts and rejected rows are excluded by the query. */
    public PageResponse<ReminderResponse> list(Long userId, ReminderFilterParams params, Pageable pageable) {
        ReminderFilterParams filters = params == null
                ? new ReminderFilterParams(null, null, null, null) : params;
        Instant now = clock.instant();
        return PageMapper.toPageResponse(
                reminderRepository.findOwnReminders(userId, filters.status(), filters.type(),
                        filters.from(), filters.to(), pageable),
                reminder -> reminderMapper.toResponse(reminder, now));
    }

    /** Sprint 2: GET /reminders/today - computed occurrences of the local day. */
    public List<ReminderOccurrenceResponse> today(Long userId) {
        Instant now = clock.instant();
        LocalDate today = now.atZone(zone).toLocalDate();
        Instant dayStart = today.atStartOfDay(zone).toInstant();
        Instant dayEnd = today.plusDays(1).atStartOfDay(zone).toInstant();

        return reminderRepository.findRelevantForDay(userId, dayStart, dayEnd).stream()
                .map(reminder -> reminderMapper.toOccurrence(reminder, reminder.getRemindAt(), now))
                .sorted(Comparator.comparing(ReminderOccurrenceResponse::time))
                .toList();
    }

    /** Sprint 2: GET /reminders/{id}. */
    public ReminderResponse get(Long userId, Long reminderId) {
        return reminderMapper.toResponse(owned(userId, reminderId), clock.instant());
    }

    /**
     * Sprint 2: PUT /reminders/{id}.
     *
     * <p>Only a live reminder is editable: a draft is edited through 3.2.4 ({@code 409 BIZ-004})
     * and a completed or cancelled reminder is terminal, so editing it is rejected with the same
     * code.</p>
     */
    @Transactional
    public ReminderResponse update(Long userId, Long reminderId, UpdateReminderRequest request) {
        Reminder reminder = owned(userId, reminderId);
        if (reminder.getStatus() == ReminderStatus.DRAFT) {
            throw ConflictException.invalidState("پیش‌نویس را از مسیر /drafts ویرایش کنید");
        }
        if (reminder.getStatus() != ReminderStatus.CONFIRMED) {
            throw ConflictException.invalidState("این یادآور در وضعیت قابل ویرایش نیست");
        }
        Instant now = clock.instant();
        requireFuture(request.remindAt(), now, "زمان یادآور باید در آینده باشد");
        reminderMapper.applyUpdate(reminder, request);
        reminder.setConfirmedAt(now);
        // The occurrence moved: the new time must notify again.
        reminder.clearNotificationSent();
        return reminderMapper.toResponse(reminderRepository.save(reminder), now);
    }

    /**
     * Sprint 2: PATCH /reminders/{id}/complete.
     *
     * <p>The row becomes {@code COMPLETED} with {@code completedAt} and a {@code DONE} action is
     * logged (ERD D22).</p>
     */
    @Transactional
    public ReminderResponse complete(Long userId, Long reminderId) {
        Reminder reminder = owned(userId, reminderId);
        Instant now = clock.instant();
        requireConfirmed(reminder, "این یادآور قابل تکمیل نیست");
        logAction(reminder, ReminderActionType.DONE);
        reminder.setStatus(ReminderStatus.COMPLETED);
        reminder.setCompletedAt(now);
        return reminderMapper.toResponse(reminderRepository.save(reminder), now);
    }

    /** Sprint 2: PATCH /reminders/{id}/snooze - shifts {@code remindAt} by N minutes (max 1440). */
    @Transactional
    public ReminderResponse snooze(Long userId, Long reminderId, SnoozeReminderRequest request) {
        Reminder reminder = owned(userId, reminderId);
        Instant now = clock.instant();
        requireConfirmed(reminder, "این یادآور قابل تعویق نیست");
        int minutes = request == null || request.minutes() == null
                ? DEFAULT_SNOOZE_MINUTES : request.minutes();
        Instant base = reminder.getRemindAt() == null || reminder.getRemindAt().isBefore(now)
                ? now : reminder.getRemindAt();
        reminder.setRemindAt(base.plusSeconds(minutes * 60L));
        reminder.clearNotificationSent();
        logAction(reminder, ReminderActionType.SNOOZE);
        return reminderMapper.toResponse(reminderRepository.save(reminder), now);
    }

    /**
     * Sprint 2: PATCH /reminders/{id}/dismiss - skips the reminder: it becomes {@code CANCELLED}
     * (ERD D22).
     */
    @Transactional
    public ReminderResponse dismiss(Long userId, Long reminderId) {
        Reminder reminder = owned(userId, reminderId);
        Instant now = clock.instant();
        requireConfirmed(reminder, "این یادآور قابل رد کردن نیست");
        logAction(reminder, ReminderActionType.DISMISS);
        reminder.setStatus(ReminderStatus.CANCELLED);
        return reminderMapper.toResponse(reminderRepository.save(reminder), now);
    }

    /**
     * Records that the due notification of a reminder has been dispatched (called by the
     * scheduler). Re-reading the row keeps the marker idempotent under concurrent polls.
     */
    @Transactional
    public void markNotificationSent(Long reminderId) {
        reminderRepository.findById(reminderId).ifPresent(reminder -> {
            reminder.markNotificationSent(clock.instant());
            reminderRepository.save(reminder);
        });
    }

    /** Sprint 2: DELETE /reminders/{id} - hard delete; actions and deliveries cascade. */
    @Transactional
    public void delete(Long userId, Long reminderId) {
        reminderRepository.delete(owned(userId, reminderId));
    }

    /** Sprint 2: GET /schedule?date= - one local day of reminders and non-cancelled appointments. */
    public ScheduleResponse schedule(Long userId, LocalDate date) {
        LocalDate day = date == null ? clock.instant().atZone(zone).toLocalDate() : date;
        Instant now = clock.instant();
        Instant dayStart = day.atStartOfDay(zone).toInstant();
        Instant dayEnd = day.plusDays(1).atStartOfDay(zone).toInstant();

        List<ReminderOccurrenceResponse> occurrences =
                reminderRepository.findRelevantForDay(userId, dayStart, dayEnd).stream()
                        .map(reminder -> reminderMapper.toOccurrence(reminder,
                                reminder.getRemindAt(), now))
                        .sorted(Comparator.comparing(ReminderOccurrenceResponse::time))
                        .toList();

        List<ir.ArkByte.hamyar.appointment.api.dto.AppointmentSummaryResponse> appointments =
                appointmentRepository.findPatientAppointments(userId, SCHEDULED_STATUSES, dayStart, dayEnd,
                                PageRequest.of(0, MAX_SCHEDULE_APPOINTMENTS))
                        .getContent().stream()
                        .map(appointment -> appointmentMapper.toSummary(appointment, false))
                        .toList();

        return reminderMapper.toSchedule(day, occurrences, appointments);
    }

    /** The user's lead time; the documented default applies when no preferences row exists yet. */
    public int leadTimeMinutes(Long userId) {
        return userPreferenceRepository.findByUserId(userId)
                .map(UserPreference::getReminderLeadTimeMinutes)
                .filter(value -> value != null)
                .orElse(UserPreference.DEFAULT_REMINDER_LEAD_TIME_MINUTES);
    }

    /**
     * Creates or re-times the single reminder of an appointment.
     *
     * <p>The occurrence is always {@code startAt - leadTime} of the patient, which is why there is
     * one reminder per appointment and no offsets. When the occurrence already lies in the past
     * (a visit booked later than the lead time allows), the existing reminder is cancelled rather
     * than left to fire an outdated message.</p>
     *
     * @return the live reminder, or {@code null} when it could not be scheduled
     */
    @Transactional
    public Reminder syncAppointmentReminder(Appointment appointment) {
        Instant now = clock.instant();
        Instant remindAt = appointment.getStartAt()
                .minus(Duration.ofMinutes(leadTimeMinutes(appointment.getPatient().getId())));
        List<Reminder> existing = reminderRepository.findByAppointmentIdAndSource(appointment.getId(),
                ReminderSource.APPOINTMENT);

        if (!remindAt.isAfter(now)) {
            existing.stream()
                    .filter(reminder -> reminder.getStatus() == ReminderStatus.CONFIRMED)
                    .forEach(reminder -> {
                        reminder.setStatus(ReminderStatus.CANCELLED);
                        reminderRepository.save(reminder);
                    });
            return null;
        }

        Reminder reminder = existing.isEmpty() ? null : existing.get(0);
        if (reminder == null) {
            reminder = new Reminder(appointment.getPatient(), appointmentReminderTitle(appointment));
            reminder.setAppointment(appointment);
            reminder.setSource(ReminderSource.APPOINTMENT);
            reminder.setReminderType(ReminderType.APPOINTMENT);
        } else if (reminder.getStatus() != ReminderStatus.CONFIRMED) {
            reminder.setStatus(ReminderStatus.CONFIRMED);
        }
        reminder.setTitle(appointmentReminderTitle(appointment));
        reminder.setRemindAt(remindAt);
        reminder.setConfirmedAt(now);
        reminder.clearNotificationSent();
        Reminder saved = reminderRepository.save(reminder);

        // One reminder per appointment: close any duplicate a previous state may have left behind.
        existing.stream().skip(1)
                .filter(duplicate -> duplicate.getStatus() == ReminderStatus.CONFIRMED)
                .forEach(duplicate -> {
                    duplicate.setStatus(ReminderStatus.CANCELLED);
                    reminderRepository.save(duplicate);
                });
        return saved;
    }

    /** Cancels (never deletes) the appointment reminders so the delivery history stays honest. */
    @Transactional
    public void cancelAppointmentReminders(Appointment appointment) {
        reminderRepository.findByAppointmentIdAndSource(appointment.getId(), ReminderSource.APPOINTMENT)
                .stream()
                .filter(reminder -> reminder.getStatus() == ReminderStatus.CONFIRMED)
                .forEach(reminder -> {
                    reminder.setStatus(ReminderStatus.CANCELLED);
                    reminderRepository.save(reminder);
                });
    }

    /**
     * Recomputes the reminders of every future appointment of a patient, used when the lead-time
     * preference changes.
     */
    @Transactional
    public void realignAppointmentReminders(Long userId) {
        List<Appointment> upcoming = appointmentRepository.findUpcomingForPatient(userId,
                List.of(AppointmentStatus.PENDING, AppointmentStatus.CONFIRMED), clock.instant());
        upcoming.forEach(this::syncAppointmentReminder);
    }

    private static String appointmentReminderTitle(Appointment appointment) {
        return "یادآوری نوبت " + appointment.getDoctor().getUser().getFullName();
    }

    private Reminder owned(Long userId, Long reminderId) {
        return reminderRepository.findByIdAndUserId(reminderId, userId)
                .orElseThrow(() -> new ResourceNotFoundException("یادآور یافت نشد"));
    }

    private void requireConfirmed(Reminder reminder, String message) {
        if (reminder.getStatus() != ReminderStatus.CONFIRMED) {
            throw ConflictException.invalidState(message);
        }
    }

    private void logAction(Reminder reminder, ReminderActionType action) {
        reminderActionRepository.save(new ReminderAction(reminder, reminder.getUser(), action));
    }

    private static void requireFuture(Instant instant, Instant now, String message) {
        if (instant == null || !instant.isAfter(now)) {
            throw new BusinessRuleViolationException(message);
        }
    }
}
