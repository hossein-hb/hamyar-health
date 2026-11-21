package ir.ArkByte.hamyar.appointment.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import ir.ArkByte.hamyar.appointment.domain.Prescription;

/**
 * Persistence access for {@link Prescription} headers.
 *
 * <p>Prescriptions are part of the medical record and are audited by database triggers, but API v2
 * does not expose a prescription endpoint; the inherited CRUD surface is therefore the whole
 * contract for now.</p>
 */
@Repository
public interface PrescriptionRepository extends JpaRepository<Prescription, Long> {
}
