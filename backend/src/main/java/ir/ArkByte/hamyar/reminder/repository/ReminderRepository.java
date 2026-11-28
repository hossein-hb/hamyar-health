package ir.ArkByte.hamyar.reminder.repository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import ir.ArkByte.hamyar.reminder.domain.Reminder;
import ir.ArkByte.hamyar.reminder.domain.ReminderSource;
import ir.ArkByte.hamyar.reminder.domain.ReminderStatus;
import ir.ArkByte.hamyar.reminder.domain.ReminderType;

/**
 * Persistence access for {@link Reminder} rows, including unconfirmed AI drafts.
 *
 * <p>A reminder is a single row with one occurrence stored in {@code remindAt}.</p>
 */
@Repository
public interface ReminderRepository extends JpaRepository<Reminder, Long> {

    /** API 2.2.4-2.2.9 and 3.2.3-3.2.6: a reminder or draft is visible to its owner only. */
    Optional<Reminder> findByIdAndUserId(Long id, Long userId);

    /**
     * API 2.2.2: the caller's confirmed reminders. Draft and rejected rows belong to the draft
     * resource and are excluded; {@code status}, {@code type}, {@code from} and {@code to} are
     * optional filters (pass {@code null} to disable one).
     */
    @Query("""
            select r
              from Reminder r
             where r.user.id = :userId
               and r.status <> ir.ArkByte.hamyar.reminder.domain.ReminderStatus.DRAFT
               and r.status <> ir.ArkByte.hamyar.reminder.domain.ReminderStatus.REJECTED
               and (:status is null or r.status = :status)
               and (:type is null or r.reminderType = :type)
               and (:from is null or r.remindAt >= :from)
               and (:to is null or r.remindAt < :to)
            """)
    Page<Reminder> findOwnReminders(@Param("userId") Long userId,
                                    @Param("status") ReminderStatus status,
                                    @Param("type") ReminderType type,
                                    @Param("from") Instant from,
                                    @Param("to") Instant to,
                                    Pageable pageable);

    /**
     * API 2.2.3 and 2.3.1: confirmed reminders whose occurrence falls inside one day.
     */
    @Query("""
            select r
              from Reminder r
             where r.user.id = :userId
               and r.status = ir.ArkByte.hamyar.reminder.domain.ReminderStatus.CONFIRMED
               and r.remindAt >= :dayStart
               and r.remindAt < :dayEnd
             order by r.remindAt asc
            """)
    List<Reminder> findRelevantForDay(@Param("userId") Long userId,
                                      @Param("dayStart") Instant dayStart,
                                      @Param("dayEnd") Instant dayEnd);

    /**
     * Due-reminder poll of the scheduler: confirmed rows whose next occurrence has arrived and that
     * have not been notified yet. The owner is fetched with the row because the scheduler runs
     * outside a transaction.
     */
    @EntityGraph(attributePaths = {"user"})
    @Query("""
            select r
              from Reminder r
             where r.status = ir.ArkByte.hamyar.reminder.domain.ReminderStatus.CONFIRMED
               and r.remindAt is not null
               and r.remindAt <= :now
               and r.notificationSentAt is null
             order by r.remindAt asc
            """)
    List<Reminder> findDueForNotification(@Param("now") Instant now, Pageable pageable);

    /**
     * API 3.5.6: the rows to cancel when the appointment is cancelled (only live reminders are
     * touched).
     */
    List<Reminder> findByAppointmentIdAndStatus(Long appointmentId, ReminderStatus status);

    /** API 3.5.11: the {@code source=APPOINTMENT} rows replaced by a new offset set. */
    List<Reminder> findByAppointmentIdAndSource(Long appointmentId, ReminderSource source);

    /** API 4.3.1: the reminder section of the personal data export. */
    List<Reminder> findByUserIdOrderByCreatedAtDesc(Long userId);
}
