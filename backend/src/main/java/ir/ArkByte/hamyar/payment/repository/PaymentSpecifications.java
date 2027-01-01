package ir.ArkByte.hamyar.payment.repository;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import org.springframework.data.jpa.domain.Specification;

import ir.ArkByte.hamyar.doctor.domain.Doctor;
import ir.ArkByte.hamyar.payment.domain.Payment;
import ir.ArkByte.hamyar.payment.domain.PaymentPurpose;
import ir.ArkByte.hamyar.payment.domain.PaymentStatus;
import ir.ArkByte.hamyar.user.domain.User;
import jakarta.persistence.criteria.Join;
import jakarta.persistence.criteria.JoinType;
import jakarta.persistence.criteria.Predicate;
import jakarta.persistence.criteria.Root;

/**
 * Dynamic predicates for the administrator transaction list over the existing payment rows.
 * Optional filters are added only when supplied so PostgreSQL never has to infer a null parameter.
 */
public final class PaymentSpecifications {

    private static final int MAX_SEARCH_LENGTH = 120;

    private PaymentSpecifications() {
    }

    public static Specification<Payment> forAdmin(PaymentPurpose purpose, PaymentStatus status,
                                                   Instant from, Instant to, Long userId,
                                                   Long doctorId, Long appointmentId, String q) {
        return (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            if (purpose != null) {
                predicates.add(cb.equal(root.get("purpose"), purpose));
            }
            if (status != null) {
                predicates.add(cb.equal(root.get("status"), status));
            }
            if (from != null) {
                predicates.add(cb.greaterThanOrEqualTo(root.<Instant>get("createdAt"), from));
            }
            if (to != null) {
                predicates.add(cb.lessThan(root.<Instant>get("createdAt"), to));
            }
            if (userId != null) {
                predicates.add(cb.equal(root.get("user").get("id"), userId));
            }
            if (doctorId != null) {
                predicates.add(cb.equal(root.get("doctor").get("id"), doctorId));
            }
            if (appointmentId != null) {
                predicates.add(cb.equal(root.get("appointment").get("id"), appointmentId));
            }
            if (q != null && !q.isBlank()) {
                predicates.add(searchPredicate(root, cb, q));
            }
            return cb.and(predicates.toArray(Predicate[]::new));
        };
    }

    private static Predicate searchPredicate(Root<Payment> root,
                                             jakarta.persistence.criteria.CriteriaBuilder cb,
                                             String rawTerm) {
        String term = rawTerm.trim().toLowerCase(Locale.ROOT);
        if (term.length() > MAX_SEARCH_LENGTH) {
            term = term.substring(0, MAX_SEARCH_LENGTH);
        }
        String escaped = term.replace("\\", "\\\\")
                .replace("%", "\\%").replace("_", "\\_");
        String pattern = "%" + escaped + "%";

        Join<Payment, User> user = root.join("user", JoinType.LEFT);
        Join<Payment, Doctor> doctor = root.join("doctor", JoinType.LEFT);
        Join<Doctor, User> doctorUser = doctor.join("user", JoinType.LEFT);

        List<Predicate> matches = new ArrayList<>();
        matches.add(cb.like(cb.lower(root.<String>get("gatewayReference")), pattern, '\\'));
        matches.add(cb.like(cb.lower(root.<String>get("description")), pattern, '\\'));
        matches.add(cb.like(cb.lower(root.<String>get("gateway")), pattern, '\\'));
        matches.add(cb.like(cb.lower(user.<String>get("fullName")), pattern, '\\'));
        matches.add(cb.like(cb.lower(user.<String>get("email")), pattern, '\\'));
        matches.add(cb.like(cb.lower(doctorUser.<String>get("fullName")), pattern, '\\'));

        Long id = parseLong(term);
        if (id != null) {
            matches.add(cb.equal(root.get("id"), id));
            matches.add(cb.equal(root.get("appointment").get("id"), id));
            matches.add(cb.equal(root.get("user").get("id"), id));
            matches.add(cb.equal(root.get("doctor").get("id"), id));
        }
        return cb.or(matches.toArray(Predicate[]::new));
    }

    private static Long parseLong(String value) {
        try {
            return Long.valueOf(value);
        } catch (NumberFormatException notAnId) {
            return null;
        }
    }
}
