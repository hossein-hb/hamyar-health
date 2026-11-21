package ir.ArkByte.hamyar.assessment.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import ir.ArkByte.hamyar.assessment.domain.AiAssessment;

/**
 * Persistence access for stored {@link AiAssessment} results.
 *
 * <p>Assessments are health data, so every query is scoped to the owning user.</p>
 */
@Repository
public interface AiAssessmentRepository extends JpaRepository<AiAssessment, Long> {

    /** API 4.1.3: paginated history of the caller's assessments, newest first. */
    @EntityGraph(attributePaths = "recommendedSpecialty")
    Page<AiAssessment> findByUserIdOrderByCreatedAtDesc(Long userId, Pageable pageable);

    /** API 4.1.4 / 4.1.5 / 4.1.6 / 4.1.7 and the 3.5.2 assessment link: owner-only access. */
    @EntityGraph(attributePaths = "recommendedSpecialty")
    Optional<AiAssessment> findByIdAndUserId(Long id, Long userId);

    /** API 4.3.1: the assessment section of the personal data export. */
    @EntityGraph(attributePaths = "recommendedSpecialty")
    List<AiAssessment> findByUserIdOrderByCreatedAtDesc(Long userId);
}
