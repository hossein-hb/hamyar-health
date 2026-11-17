package ir.ArkByte.hamyar.doctor.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import ir.ArkByte.hamyar.doctor.domain.Specialty;

/**
 * Persistence access for the {@code specialties} reference table.
 */
@Repository
public interface SpecialtyRepository extends JpaRepository<Specialty, Integer> {

    /** API 3.4.1: the specialty picker, alphabetically ordered. */
    List<Specialty> findAllByOrderByNameAsc();

    /** API 3.7.5: {@code 409 BIZ-001} when the name already exists ({@code uq_specialties_name}). */
    boolean existsByNameIgnoreCase(String name);

    /** Used by the assessment and voice flows to resolve a suggested specialty name. */
    Optional<Specialty> findByNameIgnoreCase(String name);
}
