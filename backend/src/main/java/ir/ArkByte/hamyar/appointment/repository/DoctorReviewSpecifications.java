package ir.ArkByte.hamyar.appointment.repository;

import org.springframework.data.jpa.domain.Specification;

import ir.ArkByte.hamyar.appointment.domain.DoctorReview;
import ir.ArkByte.hamyar.appointment.domain.ReviewModerationStatus;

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

    /** Reviews of every moderation status, or only the requested one. */
    public static Specification<DoctorReview> withStatus(ReviewModerationStatus status) {
        return (root, query, cb) -> status == null
                ? cb.conjunction()
                : cb.equal(root.get("moderationStatus"), status);
    }
}
