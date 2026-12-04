package ir.ArkByte.hamyar.doctor.repository;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import org.springframework.data.jpa.domain.Specification;

import ir.ArkByte.hamyar.doctor.domain.AvailabilitySlot;
import ir.ArkByte.hamyar.doctor.domain.Doctor;
import ir.ArkByte.hamyar.doctor.domain.DoctorVerificationStatus;
import ir.ArkByte.hamyar.doctor.domain.SlotSessionType;
import jakarta.persistence.criteria.Predicate;
import jakarta.persistence.criteria.Root;
import jakarta.persistence.criteria.Subquery;

/**
 * Dynamic predicate of the doctor search (API 3.4.2).
 *
 * <p>{@code VERIFIED} is always part of the specification; every other filter is added only when it
 * has a value, so a nullable parameter is never compared with {@code ? is null} — PostgreSQL cannot
 * infer the type of such a parameter and rejects the whole statement.</p>
 */
public final class DoctorSpecifications {

    private DoctorSpecifications() {
    }

    /**
     * Verified doctors matching the optional filters. {@code sessionType} matches doctors publishing
     * an open future slot of that type ({@code BOTH} satisfies either request); the
     * {@code [dayStart, dayEnd)} window matches doctors with an open slot starting inside it.
     */
    public static Specification<Doctor> verified(Integer specialtyId, SlotSessionType sessionType,
                                                 String name, Instant dayStart, Instant dayEnd,
                                                 Long provinceId, Long cityId, String districtKey,
                                                 Instant now) {
        return (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            predicates.add(cb.equal(root.get("verificationStatus"), DoctorVerificationStatus.VERIFIED));
            if (specialtyId != null) {
                predicates.add(cb.equal(root.get("specialty").get("id"), specialtyId));
            }
            if (name != null) {
                predicates.add(cb.like(cb.lower(root.get("user").get("fullName")),
                        "%" + name.toLowerCase(Locale.ROOT) + "%"));
            }
            if (provinceId != null) {
                predicates.add(cb.equal(root.get("address").get("city").get("province").get("id"),
                        provinceId));
            }
            if (cityId != null) {
                predicates.add(cb.equal(root.get("address").get("city").get("id"), cityId));
            }
            if (districtKey != null) {
                predicates.add(cb.equal(root.get("address").get("districtKey"), districtKey));
            }
            if (sessionType != null) {
                Subquery<Long> offered = query.subquery(Long.class);
                Root<AvailabilitySlot> slot = offered.from(AvailabilitySlot.class);
                offered.select(slot.get("id")).where(
                        cb.equal(slot.get("doctor"), root),
                        cb.isTrue(slot.<Boolean>get("isOpen")),
                        cb.greaterThan(slot.<Instant>get("startAt"), now),
                        cb.or(cb.equal(slot.get("sessionType"), sessionType),
                                cb.equal(slot.get("sessionType"), SlotSessionType.BOTH)));
                predicates.add(cb.exists(offered));
            }
            if (dayStart != null && dayEnd != null) {
                Subquery<Long> available = query.subquery(Long.class);
                Root<AvailabilitySlot> daySlot = available.from(AvailabilitySlot.class);
                available.select(daySlot.get("id")).where(
                        cb.equal(daySlot.get("doctor"), root),
                        cb.isTrue(daySlot.<Boolean>get("isOpen")),
                        cb.greaterThanOrEqualTo(daySlot.<Instant>get("startAt"), dayStart),
                        cb.lessThan(daySlot.<Instant>get("startAt"), dayEnd));
                predicates.add(cb.exists(available));
            }
            return cb.and(predicates.toArray(Predicate[]::new));
        };
    }
}
