package ir.ArkByte.hamyar.reminder.repository;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

import org.springframework.data.jpa.domain.Specification;

import ir.ArkByte.hamyar.reminder.domain.Reminder;
import ir.ArkByte.hamyar.reminder.domain.ReminderStatus;
import ir.ArkByte.hamyar.reminder.domain.ReminderType;
import jakarta.persistence.criteria.Predicate;

/**
 * Dynamic predicates of {@code GET /reminders} (API 2.2.2).
 *
 * <p>Only the filters that carry a value reach the query, so no nullable parameter is compared with
 * {@code ? is null} (PostgreSQL rejects those statements with "could not determine data type of
 * parameter"). The owner predicate is always applied.</p>
 */
public final class ReminderSpecifications {

    private ReminderSpecifications() {
    }

    /** The caller's own reminders, optionally narrowed by status, type and the remind-at window. */
    public static Specification<Reminder> ownedBy(Long userId, ReminderStatus status, ReminderType type,
                                                  Instant from, Instant to) {
        return (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            predicates.add(cb.equal(root.get("user").get("id"), userId));
            if (status != null) {
                predicates.add(cb.equal(root.get("status"), status));
            }
            if (type != null) {
                predicates.add(cb.equal(root.get("reminderType"), type));
            }
            if (from != null) {
                predicates.add(cb.greaterThanOrEqualTo(root.<Instant>get("remindAt"), from));
            }
            if (to != null) {
                predicates.add(cb.lessThan(root.<Instant>get("remindAt"), to));
            }
            return cb.and(predicates.toArray(Predicate[]::new));
        };
    }
}
