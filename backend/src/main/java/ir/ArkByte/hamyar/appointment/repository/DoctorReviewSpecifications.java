package ir.ArkByte.hamyar.appointment.repository;

import org.springframework.data.jpa.domain.Specification;

import ir.ArkByte.hamyar.appointment.domain.DoctorReview;

/**
 * Predicate of the review moderation queue (API 3.7.7).
 *
 * <p>The approval filter is only added when it has a value: a nullable parameter is never compared
 * with {@code ? is null}, which PostgreSQL rejects with "could not determine data type of
 * parameter".</p>
 */
public final class DoctorReviewSpecifications {

    private DoctorReviewSpecifications() {
    }

    /** Reviews of both approval states, or only the requested one. */
    public static Specification<DoctorReview> withApproval(Boolean isApproved) {
        return (root, query, cb) -> isApproved == null
                ? cb.conjunction()
                : cb.equal(root.get("isApproved"), isApproved);
    }
}
