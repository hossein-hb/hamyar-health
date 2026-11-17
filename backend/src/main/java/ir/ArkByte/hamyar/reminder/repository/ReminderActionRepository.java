package ir.ArkByte.hamyar.reminder.repository;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import ir.ArkByte.hamyar.reminder.domain.ReminderAction;

/**
 * Persistence access for the append-only DONE/SNOOZE/DISMISS history of a reminder.
 */
@Repository
public interface ReminderActionRepository extends JpaRepository<ReminderAction, Long> {

    /** Occurrence history of one reminder (API 2.2.6-2.2.8), newest first. */
    List<ReminderAction> findByReminderIdOrderByActedAtDesc(Long reminderId);
}
