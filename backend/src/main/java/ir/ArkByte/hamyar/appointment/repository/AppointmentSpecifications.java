package ir.ArkByte.hamyar.appointment.repository;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;

import org.springframework.data.jpa.domain.Specification;

import ir.ArkByte.hamyar.appointment.domain.Appointment;
import ir.ArkByte.hamyar.appointment.domain.AppointmentStatus;
import ir.ArkByte.hamyar.appointment.domain.ConsultationType;
import jakarta.persistence.criteria.Predicate;

/**
 * Dynamic predicates of the two appointment list queries (API 3.5.3 and 3.4.14).
 *
 * <p>An optional filter is added only when it has a value. A nullable parameter is never bound to a
 * {@code ? is null} comparison: PostgreSQL cannot infer the type of that parameter and rejects the
 * whole statement ({@code could not determine data type of parameter $n}), so the old
 * {@code :param is null or ...} JPQL recipes returned 500 on every unfiltered request.</p>
 *
 * <p>The ownership predicate is always part of the specification, so no combination of filters can
 * widen the result to another user's appointments.</p>
 */
public final class AppointmentSpecifications {

    private AppointmentSpecifications() {
    }

    /**
     * The caller's own appointments: {@code patientId} is mandatory, while {@code statuses},
     * {@code from} and {@code to} are optional (a {@code null} collection or empty list disables the
     * status filter).
     */
    public static Specification<Appointment> ownedBy(Long patientId,
                                                     Collection<AppointmentStatus> statuses,
                                                     Instant from, Instant to) {
        return (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            predicates.add(cb.equal(root.get("patient").get("id"), patientId));
            if (statuses != null && !statuses.isEmpty()) {
                predicates.add(root.get("status").in(statuses));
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

    /**
     * The administrator list: every filter is optional and no ownership predicate is added. A
     * {@code null} collection or empty list disables the status filter; {@code from} and {@code to}
     * bound {@code startAt} as {@code [from, to)}.
     */
    public static Specification<Appointment> forAdmin(Collection<AppointmentStatus> statuses,
                                                      Instant from, Instant to,
                                                      Long patientId, Long doctorId) {
        return (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            if (statuses != null && !statuses.isEmpty()) {
                predicates.add(root.get("status").in(statuses));
            }
            if (from != null) {
                predicates.add(cb.greaterThanOrEqualTo(root.<Instant>get("startAt"), from));
            }
            if (to != null) {
                predicates.add(cb.lessThan(root.<Instant>get("startAt"), to));
            }
            if (patientId != null) {
                predicates.add(cb.equal(root.get("patient").get("id"), patientId));
            }
            if (doctorId != null) {
                predicates.add(cb.equal(root.get("doctor").get("id"), doctorId));
            }
            return cb.and(predicates.toArray(Predicate[]::new));
        };
    }

    /**
     * A doctor's appointments: {@code doctorId} is mandatory, while {@code status},
     * {@code sessionType} and the {@code [dayStart, dayEnd)} window are optional.
     */
    public static Specification<Appointment> heldByDoctor(Long doctorId, AppointmentStatus status,
                                                          ConsultationType sessionType,
                                                          Instant dayStart, Instant dayEnd) {
        return (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            predicates.add(cb.equal(root.get("doctor").get("id"), doctorId));
            if (status != null) {
                predicates.add(cb.equal(root.get("status"), status));
            }
            if (sessionType != null) {
                predicates.add(cb.equal(root.get("sessionType"), sessionType));
            }
            if (dayStart != null) {
                predicates.add(cb.greaterThanOrEqualTo(root.<Instant>get("startAt"), dayStart));
            }
            if (dayEnd != null) {
                predicates.add(cb.lessThan(root.<Instant>get("startAt"), dayEnd));
            }
            return cb.and(predicates.toArray(Predicate[]::new));
        };
    }
}
