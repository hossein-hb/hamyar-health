package ir.ArkByte.hamyar.appointment.repository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import ir.ArkByte.hamyar.appointment.domain.DoctorReview;

/**
 * Persistence access for moderated {@link DoctorReview} rows (ERD D18).
 */
@Repository
public interface DoctorReviewRepository extends JpaRepository<DoctorReview, Long>,
        JpaSpecificationExecutor<DoctorReview> {

    /** API 3.7.7: the moderation queue, built from {@code DoctorReviewSpecifications}. */
    @Override
    @EntityGraph(attributePaths = {"patient", "doctor", "doctor.user", "approvedBy"})
    Page<DoctorReview> findAll(Specification<DoctorReview> spec, Pageable pageable);

    /** API 3.7.9: complete details of one review for the moderation console. */
    @EntityGraph(attributePaths = {"patient", "doctor", "doctor.user", "approvedBy"})
    @Query("select r from DoctorReview r where r.id = :id")
    Optional<DoctorReview> findDetailedById(@Param("id") Long id);

    /** API 4.3.3: public reviews of a doctor, approved only; newest first via the pageable sort. */
    @EntityGraph(attributePaths = {"patient", "doctor", "doctor.user"})
    @Query("""
            select r
              from DoctorReview r
             where r.doctor.id = :doctorId
               and r.moderationStatus = ir.ArkByte.hamyar.appointment.domain.ReviewModerationStatus.APPROVED
            """)
    Page<DoctorReview> findApprovedByDoctor(@Param("doctorId") Long doctorId, Pageable pageable);

    /** API 4.3.2: one review per appointment ({@code 409 BIZ-001}). */
    boolean existsByAppointmentId(Long appointmentId);

    /** API 4.3.4: only the author may delete their review. */
    @EntityGraph(attributePaths = {"patient", "doctor", "doctor.user"})
    Optional<DoctorReview> findByIdAndPatientId(Long id, Long patientId);

    /**
     * Doctor profile rating (API 3.4.2 / 3.4.3): average and count over approved reviews. The
     * average is {@code 0} when the doctor has no approved review yet.
     */
    @Query("""
            select coalesce(avg(r.rating), 0) as average, count(r) as reviewCount
              from DoctorReview r
             where r.doctor.id = :doctorId
               and r.moderationStatus = ir.ArkByte.hamyar.appointment.domain.ReviewModerationStatus.APPROVED
            """)
    RatingSummary summarizeApproved(@Param("doctorId") Long doctorId);

    /** One approved-review average and count for every doctor in a discovery result set. */
    @Query("""
            select r.doctor.id as doctorId, avg(r.rating) as average, count(r) as reviewCount
              from DoctorReview r
             where r.doctor.id in :doctorIds
               and r.moderationStatus = ir.ArkByte.hamyar.appointment.domain.ReviewModerationStatus.APPROVED
             group by r.doctor.id
            """)
    List<RatingSummaryByDoctor> summarizeApprovedForDoctors(
            @Param("doctorIds") Collection<Long> doctorIds);

    /** Projection returned by {@link #summarizeApproved(Long)}. */
    interface RatingSummary {

        Double getAverage();

        long getReviewCount();
    }

        /** Grouped projection for the ratings of multiple doctors. */
        interface RatingSummaryByDoctor extends RatingSummary {

                Long getDoctorId();
        }
}
