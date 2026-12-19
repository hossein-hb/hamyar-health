package ir.ArkByte.hamyar.service;

import static org.junit.jupiter.api.Assertions.assertSame;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.CriteriaQuery;
import jakarta.persistence.criteria.Path;
import jakarta.persistence.criteria.Predicate;
import jakarta.persistence.criteria.Root;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import ir.ArkByte.hamyar.appointment.domain.DoctorReview;
import ir.ArkByte.hamyar.appointment.domain.ReviewModerationStatus;
import ir.ArkByte.hamyar.appointment.repository.DoctorReviewSpecifications;

/** The moderation queue filter only compares rows with the requested status. */
@ExtendWith(MockitoExtension.class)
class DoctorReviewSpecificationsTest {

    @Mock private Root<DoctorReview> root;
    @Mock private CriteriaQuery<?> query;
    @Mock private CriteriaBuilder cb;
    @Mock private Path<Object> statusPath;
    @Mock private Predicate predicate;

    @Test
    void statusFilterComparesModerationStatusColumn() {
        when(root.get("moderationStatus")).thenReturn(statusPath);
        when(cb.equal(statusPath, ReviewModerationStatus.PENDING)).thenReturn(predicate);

        Predicate result = DoctorReviewSpecifications.withStatus(ReviewModerationStatus.PENDING)
                .toPredicate(root, query, cb);

        assertSame(predicate, result);
        verify(cb).equal(statusPath, ReviewModerationStatus.PENDING);
    }

    @Test
    void nullStatusKeepsAllReviews() {
        when(cb.conjunction()).thenReturn(predicate);

        Predicate result = DoctorReviewSpecifications.withStatus(null)
                .toPredicate(root, query, cb);

        assertSame(predicate, result);
        verify(root, never()).get("moderationStatus");
    }
}
