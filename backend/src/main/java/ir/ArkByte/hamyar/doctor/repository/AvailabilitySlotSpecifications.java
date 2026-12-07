package ir.ArkByte.hamyar.doctor.repository;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

import org.springframework.data.jpa.domain.Specification;

import ir.ArkByte.hamyar.doctor.domain.AvailabilitySlot;
import ir.ArkByte.hamyar.doctor.domain.SlotSessionType;
import jakarta.persistence.criteria.Predicate;

/**
 * Dynamic predicates of the slot list queries (API 3.4.4, 3.4.11 and 3.4.5).
 *
 * <p>Optional filters are only added when present, so a missing {@code from}, {@code to} or
 * {@code sessionType} never becomes an untyped {@code null} in a {@code ? is null} comparison
 * (PostgreSQL rejects such a statement with "could not determine data type of parameter").</p>
 */
public final class AvailabilitySlotSpecifications {

    private AvailabilitySlotSpecifications() {
    }

    /**
     * Open future slots of one doctor inside the optional window; a {@code BOTH} slot matches any
     * requested session type.
     */
    public static Specification<AvailabilitySlot> open(Long doctorId, Instant from, Instant to,
                                                       SlotSessionType sessionType, Instant now) {
        return (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            predicates.add(cb.equal(root.get("doctor").get("id"), doctorId));
            predicates.add(cb.isTrue(root.<Boolean>get("isOpen")));
            predicates.add(cb.greaterThan(root.<Instant>get("startAt"), now));
            if (from != null) {
                predicates.add(cb.greaterThanOrEqualTo(root.<Instant>get("startAt"), from));
            }
            if (to != null) {
                predicates.add(cb.lessThan(root.<Instant>get("startAt"), to));
            }
            if (sessionType != null) {
                predicates.add(cb.or(cb.equal(root.get("sessionType"), sessionType),
                        cb.equal(root.get("sessionType"), SlotSessionType.BOTH)));
            }
            return cb.and(predicates.toArray(Predicate[]::new));
        };
    }

    /**
     * Every slot of one doctor inside the window, whatever its state (open, closed or past); the
     * caller derives the {@code SlotStatus} of each row. Used when a booking screen has to show why
     * a window cannot be picked, not only the ones that can.
     */
    public static Specification<AvailabilitySlot> every(Long doctorId, Instant from, Instant to,
                                                        SlotSessionType sessionType) {
        return (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            predicates.add(cb.equal(root.get("doctor").get("id"), doctorId));
            if (from != null) {
                predicates.add(cb.greaterThanOrEqualTo(root.<Instant>get("startAt"), from));
            }
            if (to != null) {
                predicates.add(cb.lessThan(root.<Instant>get("startAt"), to));
            }
            if (sessionType != null) {
                predicates.add(cb.or(cb.equal(root.get("sessionType"), sessionType),
                        cb.equal(root.get("sessionType"), SlotSessionType.BOTH)));
            }
            return cb.and(predicates.toArray(Predicate[]::new));
        };
    }

    /** One doctor's own slots in the optional window, including closed ones unless {@code onlyOpen}. */
    public static Specification<AvailabilitySlot> ownedBy(Long doctorId, Instant from, Instant to,
                                                          boolean onlyOpen) {
        return (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            predicates.add(cb.equal(root.get("doctor").get("id"), doctorId));
            if (onlyOpen) {
                predicates.add(cb.isTrue(root.<Boolean>get("isOpen")));
            }
            if (from != null) {
                predicates.add(cb.greaterThanOrEqualTo(root.<Instant>get("startAt"), from));
            }
            if (to != null) {
                predicates.add(cb.lessThan(root.<Instant>get("startAt"), to));
            }
            return cb.and(predicates.toArray(Predicate[]::new));
        };
    }
}
