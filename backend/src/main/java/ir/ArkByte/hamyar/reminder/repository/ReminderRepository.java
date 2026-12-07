package ir.ArkByte.hamyar.reminder.repository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import ir.ArkByte.hamyar.reminder.domain.Reminder;

/**
 * Persistence access for {@link Reminder} rows.
 *
 * <p>A reminder is a single row with one occurrence stored in {@code remindAt} and always belongs
 * to exactly one appointment.</p>
 */
@Repository
public interface ReminderRepository extends JpaRepository<Reminder, Long>,
        JpaSpecificationExecutor<Reminder> {

    /**
     * The caller's reminders, built from {@code ReminderSpecifications} (API 2.2.2). The appointment
     * is fetched with the row because the response exposes its start.
     */
    @Override
    @EntityGraph(attributePaths = {"appointment"})
    Page<Reminder> findAll(Specification<Reminder> spec, Pageable pageable);

    /** A reminder is visible to its owner only; otherwise the API reports it as not found. */
    Optional<Reminder> findByIdAndUserId(Long id, Long userId);

    /** Confirmed reminders whose occurrence falls inside one local day. */
    @EntityGraph(attributePaths = {"appointment"})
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
     * Dispatchable reminders of the scheduler: active, confirmed, not yet notified, still inside the
     * allowed delay window ({@code earliest .. now}), and the appointment is neither cancelled nor
     * started. The owner is fetched with the row because the scheduler runs outside a transaction.
     *
     * <p>{@code r.active} is the user's switch, so a reminder that is switched off is never part of
     * this poll and no message is produced for it.</p>
     */
    @EntityGraph(attributePaths = {"user"})
    @Query("""
            select r
              from Reminder r
             where r.active = true
               and r.status = ir.ArkByte.hamyar.reminder.domain.ReminderStatus.CONFIRMED
               and r.notificationSentAt is null
               and r.remindAt <= :now
               and r.remindAt >= :earliest
               and r.appointment.status in (ir.ArkByte.hamyar.appointment.domain.AppointmentStatus.PENDING,
                                            ir.ArkByte.hamyar.appointment.domain.AppointmentStatus.CONFIRMED)
               and r.appointment.startAt > :now
             order by r.remindAt asc
            """)
    List<Reminder> findDueForNotification(@Param("now") Instant now,
                                         @Param("earliest") Instant earliest,
                                         Pageable pageable);

    /**
     * Reminders that can never be delivered any more: their occurrence fell out of the delay window
     * (a restart or an outage), their appointment already started, or it was cancelled. They are
     * cancelled instead of being sent late.
     */
    @EntityGraph(attributePaths = {"user"})
    @Query("""
            select r
              from Reminder r
             where r.active = true
               and r.status = ir.ArkByte.hamyar.reminder.domain.ReminderStatus.CONFIRMED
               and r.notificationSentAt is null
               and (r.remindAt < :earliest
                    or r.appointment.startAt <= :now
                    or r.appointment.status not in (ir.ArkByte.hamyar.appointment.domain.AppointmentStatus.PENDING,
                                                    ir.ArkByte.hamyar.appointment.domain.AppointmentStatus.CONFIRMED))
             order by r.remindAt asc
            """)
    List<Reminder> findStaleForNotification(@Param("now") Instant now,
                                            @Param("earliest") Instant earliest,
                                            Pageable pageable);

    /** The reminders of one appointment; the booking flow keeps exactly one live row. */
    List<Reminder> findByAppointmentId(Long appointmentId);

    /** The reminder section of the personal data export. */
    List<Reminder> findByUserIdOrderByCreatedAtDesc(Long userId);
}
