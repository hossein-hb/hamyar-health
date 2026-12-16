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

import ir.ArkByte.hamyar.appointment.api.dto.AppointmentSummaryResponse;
import ir.ArkByte.hamyar.appointment.domain.Appointment;
import ir.ArkByte.hamyar.appointment.domain.AppointmentStatus;
import ir.ArkByte.hamyar.appointment.mapper.AppointmentMapper;
import ir.ArkByte.hamyar.appointment.repository.AppointmentRepository;
import ir.ArkByte.hamyar.appointment.repository.AppointmentSpecifications;
import ir.ArkByte.hamyar.common.exception.BusinessRuleViolationException;
import ir.ArkByte.hamyar.common.exception.ConflictException;
import ir.ArkByte.hamyar.common.exception.ResourceNotFoundException;
import ir.ArkByte.hamyar.common.mapper.PageMapper;
import ir.ArkByte.hamyar.common.web.PageResponse;
import ir.ArkByte.hamyar.reminder.api.dto.ReminderFilterParams;
import ir.ArkByte.hamyar.reminder.api.dto.ReminderOccurrenceResponse;
import ir.ArkByte.hamyar.reminder.api.dto.ReminderResponse;
import ir.ArkByte.hamyar.reminder.api.dto.ScheduleResponse;
import ir.ArkByte.hamyar.reminder.api.dto.UpdateReminderLeadTimeRequest;
import ir.ArkByte.hamyar.reminder.domain.Reminder;
import ir.ArkByte.hamyar.reminder.domain.ReminderStatus;
import ir.ArkByte.hamyar.reminder.domain.ReminderType;
import ir.ArkByte.hamyar.reminder.mapper.ReminderMapper;
import ir.ArkByte.hamyar.reminder.repository.ReminderRepository;
import ir.ArkByte.hamyar.reminder.repository.ReminderSpecifications;
import ir.ArkByte.hamyar.user.domain.UserPreference;
import ir.ArkByte.hamyar.user.repository.UserPreferenceRepository;

/**
 * Appointment reminder lifecycle (FR-01).
 *
 * <p>A reminder is never created, re-timed or cancelled by the user directly. It is a side effect of
 * an appointment: {@link #syncAppointmentReminder(Appointment)} creates or re-times it,
 * {@link #cancelAppointmentReminders(Appointment)} cancels it, and
 * {@link #realignAppointmentReminders(Long)} recomputes the ones that follow the user's own lead
 * time when that preference changes. The only user-side edit is the reminder's settings:
 * {@link #setLeadTime(Long, Long, UpdateReminderLeadTimeRequest)} stores the on/off switch and the
 * offset (hours + minutes), and {@link #dismiss(Long, Long)} is the shortcut that switches the
 * notification off (state {@code DISMISSED}, {@code isActive = false}).</p>
 *
 * <p>An explicit user action always wins: a {@code DISMISSED} or {@code COMPLETED} reminder is never
 * re-armed by a booking change, while a reminder the system cancelled can be activated again by the
 * next booking change.</p>
 */
@Service
@Transactional(readOnly = true)
public class ReminderService {

    private static final int MAX_SCHEDULE_APPOINTMENTS = 100;
    /** Hours part of the offset; twenty-four hours is the upper bound of the total as well. */
    private static final int MAX_REMIND_BEFORE_HOURS = 24;
    /** The minute part is a real minute, never a second hour. */
    private static final int MAX_REMIND_BEFORE_MINUTES = 59;
    private static final Collection<AppointmentStatus> SCHEDULED_STATUSES =
            List.of(AppointmentStatus.PENDING, AppointmentStatus.CONFIRMED, AppointmentStatus.COMPLETED);
    private static final Collection<AppointmentStatus> LIVE_APPOINTMENT_STATUSES =
            List.of(AppointmentStatus.PENDING, AppointmentStatus.CONFIRMED);

    private final ReminderRepository reminderRepository;
    private final UserPreferenceRepository userPreferenceRepository;
    private final AppointmentRepository appointmentRepository;
    private final ReminderMapper reminderMapper;
    private final AppointmentMapper appointmentMapper;
    private final Clock clock;
    private final ZoneId zone;

    public ReminderService(ReminderRepository reminderRepository,
                           UserPreferenceRepository userPreferenceRepository,
                           AppointmentRepository appointmentRepository,
                           ReminderMapper reminderMapper, AppointmentMapper appointmentMapper,
                           Clock clock, ZoneId zone) {
        this.reminderRepository = reminderRepository;
        this.userPreferenceRepository = userPreferenceRepository;
        this.appointmentRepository = appointmentRepository;
        this.reminderMapper = reminderMapper;
        this.appointmentMapper = appointmentMapper;
        this.clock = clock;
        this.zone = zone;
    }

    /** GET /reminders - the caller's reminders with the optional status and type filters. */
    public PageResponse<ReminderResponse> list(Long userId, ReminderFilterParams params, Pageable pageable) {
        ReminderFilterParams filters = params == null
                ? new ReminderFilterParams(null, null, null, null) : params;
        Instant now = clock.instant();
        int defaultLeadTime = leadTimeMinutes(userId);
        return PageMapper.toPageResponse(
                reminderRepository.findAll(ReminderSpecifications.ownedBy(userId, filters.status(),
                        filters.type(), filters.from(), filters.to()), pageable),
                reminder -> reminderMapper.toResponse(reminder, now, defaultLeadTime));
    }

    /** GET /reminders/today - computed occurrences of the local day. */
    public List<ReminderOccurrenceResponse> today(Long userId) {
        Instant now = clock.instant();
        int defaultLeadTime = leadTimeMinutes(userId);
        LocalDate today = now.atZone(zone).toLocalDate();
        Instant dayStart = today.atStartOfDay(zone).toInstant();
        Instant dayEnd = today.plusDays(1).atStartOfDay(zone).toInstant();

        return reminderRepository.findRelevantForDay(userId, dayStart, dayEnd).stream()
                .map(reminder -> reminderMapper.toOccurrence(reminder, reminder.getRemindAt(), now,
                        defaultLeadTime))
                .sorted(Comparator.comparing(ReminderOccurrenceResponse::time))
                .toList();
    }

    /** GET /reminders/{id}. */
    public ReminderResponse get(Long userId, Long reminderId) {
        Reminder reminder = owned(userId, reminderId);
        return reminderMapper.toResponse(reminder, clock.instant(), leadTimeMinutes(userId));
    }

    /** PATCH /reminders/{id}/complete - the row becomes {@code COMPLETED} and stops being sent. */
    @Transactional
    public ReminderResponse complete(Long userId, Long reminderId) {
        Reminder reminder = owned(userId, reminderId);
        Instant now = clock.instant();
        requireConfirmed(reminder, "این یادآور قابل تکمیل نیست");
        reminder.setStatus(ReminderStatus.COMPLETED);
        reminder.setActive(false);
        reminder.setCompletedAt(now);
        return reminderMapper.toResponse(reminderRepository.save(reminder), now,
                leadTimeMinutes(userId));
    }

    /**
     * PATCH /reminders/{id}/dismiss - the user switches the pre-appointment notification off.
     *
     * <p>Only a {@code CONFIRMED} reminder can be dismissed, and the state is {@code DISMISSED}, not
     * {@code CANCELLED}: the latter belongs to the system. The switch is stored as well, so the
     * dispatcher cannot pick the row up even if its state were changed elsewhere. Nothing of the
     * appointment itself is affected, so the "booked", "cancelled" and "rescheduled" messages
     * keep going out.</p>
     */
    @Transactional
    public ReminderResponse dismiss(Long userId, Long reminderId) {
        Reminder reminder = owned(userId, reminderId);
        Instant now = clock.instant();
        requireConfirmed(reminder, "این یادآور قابل لغو نیست");
        reminder.setStatus(ReminderStatus.DISMISSED);
        reminder.setActive(false);
        return reminderMapper.toResponse(reminderRepository.save(reminder), now,
                leadTimeMinutes(userId));
    }

    /**
     * PATCH /reminders/{id}/lead-time - the only way the user edits a reminder.
     *
     * <p>Stores the switch and the offset (hours + minutes) of this reminder, moves its occurrence
     * to {@code startAt - (hours * 60 + minutes)} and clears the sent marker, so the new time
     * notifies again exactly once. The offset becomes the reminder's own value, so a later change
     * of the account preference leaves it alone.</p>
     *
     * <p>Switching the reminder off stores {@code DISMISSED} and {@code isActive = false}: the row
     * keeps its configured time but the dispatcher never sends for it. Switching it on returns it
     * to {@code CONFIRMED}. A past time is only refused for an active reminder; a switched-off one
     * may keep any time, and turning it on later refuses a past occurrence the same way.</p>
     *
     * @throws BusinessRuleViolationException when the hours/minutes or their total are outside the
     *                                        allowed range, the appointment is cancelled or
     *                                        started, or an active reminder would fire in the past
     * @throws ConflictException              when the reminder is {@code CANCELLED} or
     *                                        {@code COMPLETED}
     */
    @Transactional
    public ReminderResponse setLeadTime(Long userId, Long reminderId,
                                        UpdateReminderLeadTimeRequest request) {
        Reminder reminder = owned(userId, reminderId);
        Instant now = clock.instant();
        requireRemindBeforeFields(request.hours(), request.minutes());
        int total = request.hours() * 60 + request.minutes();
        requireLeadTimeRange(total);
        if (reminder.getStatus() == ReminderStatus.CANCELLED
                || reminder.getStatus() == ReminderStatus.COMPLETED) {
            throw ConflictException.invalidState("این یادآور در وضعیت قابل تغییر نیست");
        }

        Appointment appointment = reminder.getAppointment();
        Instant remindAt = appointment.getStartAt().minus(Duration.ofMinutes(total));
        boolean active = Boolean.TRUE.equals(request.active());
        if (active) {
            if (appointment.getStatus() == AppointmentStatus.CANCELLED) {
                throw new BusinessRuleViolationException("نوبت این یادآور لغو شده است");
            }
            if (appointment.getStatus() == AppointmentStatus.EXPIRED) {
                throw new BusinessRuleViolationException("نوبت این یادآور منقضی شده است");
            }
            if (!LIVE_APPOINTMENT_STATUSES.contains(appointment.getStatus())) {
                throw new BusinessRuleViolationException("نوبت این یادآور فعال نیست");
            }
            if (!appointment.getStartAt().isAfter(now)) {
                throw new BusinessRuleViolationException("نوبت این یادآور شروع شده است");
            }
            if (!remindAt.isAfter(now)) {
                throw new BusinessRuleViolationException(
                        "زمان یادآوری با این مقدار پیش از اکنون است؛ مقدار کمتری انتخاب کنید");
            }
        }

        reminder.applyRemindBefore(total);
        reminder.setLeadTimeMinutes(total);
        reminder.setRemindAt(remindAt);
        reminder.clearNotificationSent();
        reminder.setActive(active);
        reminder.setStatus(active ? ReminderStatus.CONFIRMED : ReminderStatus.DISMISSED);
        if (active) {
            reminder.setConfirmedAt(now);
        }
        return reminderMapper.toResponse(reminderRepository.save(reminder), now,
                leadTimeMinutes(userId));
    }

    /**
     * Re-reads a due row right before its delivery: a reminder the user switched off (or one that
     * was already sent, or is no longer confirmed) between the poll and the send must not produce a
     * message. The query already filters on the switch; this is the check at send time.
     */
    public boolean isNotificationDue(Long reminderId) {
        return reminderRepository.findById(reminderId)
                .map(reminder -> reminder.isActive()
                        && reminder.getStatus() == ReminderStatus.CONFIRMED
                        && reminder.getNotificationSentAt() == null)
                .orElse(false);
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

    /**
     * Cancels a reminder the scheduler can no longer deliver (its window passed, or its appointment
     * started or was cancelled). A stale message is never sent after a restart.
     */
    @Transactional
    public void expireReminder(Long reminderId) {
        reminderRepository.findById(reminderId).ifPresent(reminder -> {
            if (reminder.getStatus() == ReminderStatus.CONFIRMED
                    && reminder.getNotificationSentAt() == null) {
                reminder.setStatus(ReminderStatus.CANCELLED);
                reminderRepository.save(reminder);
            }
        });
    }

    /** GET /schedule?date= - one local day of reminders and non-cancelled appointments. */
    public ScheduleResponse schedule(Long userId, LocalDate date) {
        LocalDate day = date == null ? clock.instant().atZone(zone).toLocalDate() : date;
        Instant now = clock.instant();
        int defaultLeadTime = leadTimeMinutes(userId);
        Instant dayStart = day.atStartOfDay(zone).toInstant();
        Instant dayEnd = day.plusDays(1).atStartOfDay(zone).toInstant();

        List<ReminderOccurrenceResponse> occurrences =
                reminderRepository.findRelevantForDay(userId, dayStart, dayEnd).stream()
                        .map(reminder -> reminderMapper.toOccurrence(reminder,
                                reminder.getRemindAt(), now, defaultLeadTime))
                        .sorted(Comparator.comparing(ReminderOccurrenceResponse::time))
                        .toList();

        List<AppointmentSummaryResponse> appointments =
                appointmentRepository.findAll(AppointmentSpecifications.ownedBy(userId,
                                SCHEDULED_STATUSES, dayStart, dayEnd),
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
     * Creates or re-times the single reminder of an appointment: the occurrence is always
     * {@code startAt - leadTime}, where the lead time is the reminder's own value or the patient's
     * preference. Changing the appointment's time never resets the reminder's own lead time and
     * never re-arms a reminder the user dismissed or completed.
     *
     * <p>When the occurrence already lies in the past (a visit booked later than the lead time
     * allows), no reminder is scheduled and a live one is cancelled rather than left to fire an
     * outdated message.</p>
     *
     * @return the live reminder, or {@code null} when it could not be scheduled
     */
    @Transactional
    public Reminder syncAppointmentReminder(Appointment appointment) {
        return sync(appointment, false);
    }

    /** Ids of the reminders attached to one appointment, newest first. */
    public List<Long> reminderIdsForAppointment(Long appointmentId) {
        return reminderRepository.findByAppointmentId(appointmentId).stream()
                .map(Reminder::getId)
                .filter(java.util.Objects::nonNull)
                .toList();
    }

    /** Cancels (never deletes) the appointment reminders so the delivery history stays honest. */
    @Transactional
    public void cancelAppointmentReminders(Appointment appointment) {
        reminderRepository.findByAppointmentId(appointment.getId()).stream()
                .filter(reminder -> reminder.getStatus() == ReminderStatus.CONFIRMED)
                .forEach(reminder -> reminder.setStatus(ReminderStatus.CANCELLED));
    }

    /**
     * Recomputes the reminders of every future appointment of a patient, used when the user's lead
     * time preference changes. Only the reminders that follow that preference are touched: a
     * reminder with its own {@code leadTimeMinutes}, and a reminder the user dismissed or completed,
     * keep their state.
     */
    @Transactional
    public void realignAppointmentReminders(Long userId) {
        List<Appointment> upcoming = appointmentRepository.findUpcomingForPatient(userId,
                LIVE_APPOINTMENT_STATUSES, clock.instant());
        upcoming.forEach(appointment -> sync(appointment, true));
    }

    private Reminder sync(Appointment appointment, boolean onlyDefaultLeadTime) {
        Instant now = clock.instant();
        List<Reminder> existing = reminderRepository.findByAppointmentId(appointment.getId());
        Reminder reminder = existing.isEmpty() ? null : existing.get(0);

        if (reminder != null && (reminder.getStatus() == ReminderStatus.DISMISSED
                || reminder.getStatus() == ReminderStatus.COMPLETED
                || (onlyDefaultLeadTime && reminder.getLeadTimeMinutes() != null))) {
            return reminder;
        }

        int leadTime = reminder == null
                ? leadTimeMinutes(appointment.getPatient().getId())
                : effectiveLeadTime(reminder, appointment.getPatient().getId());
        Instant remindAt = appointment.getStartAt().minus(Duration.ofMinutes(leadTime));

        if (!remindAt.isAfter(now)) {
            existing.stream()
                    .filter(stale -> stale.getStatus() == ReminderStatus.CONFIRMED)
                    .forEach(stale -> stale.setStatus(ReminderStatus.CANCELLED));
            return null;
        }

        if (reminder == null) {
            reminder = new Reminder(appointment.getPatient(), appointmentReminderTitle(appointment));
            reminder.setAppointment(appointment);
            reminder.setReminderType(ReminderType.APPOINTMENT);
        }
        reminder.setTitle(appointmentReminderTitle(appointment));
        reminder.applyRemindBefore(leadTime);
        reminder.setRemindAt(remindAt);
        reminder.setStatus(ReminderStatus.CONFIRMED);
        reminder.setActive(true);
        reminder.setConfirmedAt(now);
        reminder.clearNotificationSent();
        Reminder saved = reminderRepository.save(reminder);

        // One reminder per appointment: close any duplicate a previous state may have left behind.
        existing.stream().skip(1)
                .filter(duplicate -> duplicate.getStatus() == ReminderStatus.CONFIRMED)
                .forEach(duplicate -> duplicate.setStatus(ReminderStatus.CANCELLED));
        return saved;
    }

    private int effectiveLeadTime(Reminder reminder, Long patientId) {
        Integer custom = reminder.getLeadTimeMinutes();
        return custom != null ? custom : leadTimeMinutes(patientId);
    }

    private void requireLeadTimeRange(int minutes) {
        if (minutes < UserPreference.MIN_REMINDER_LEAD_TIME_MINUTES
                || minutes > UserPreference.MAX_REMINDER_LEAD_TIME_MINUTES) {
            throw new BusinessRuleViolationException("مقدار زمان یادآوری خارج از محدوده مجاز است");
        }
    }

    /** The two fields of the offset are independent, and the minute is a minute, not an hour. */
    private void requireRemindBeforeFields(Integer hours, Integer minutes) {
        if (hours == null || minutes == null
                || hours < 0 || hours > MAX_REMIND_BEFORE_HOURS
                || minutes < 0 || minutes > MAX_REMIND_BEFORE_MINUTES) {
            throw new BusinessRuleViolationException(
                    "ساعت باید بین ۰ تا ۲۴ و دقیقه بین ۰ تا ۵۹ باشد");
        }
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
}
