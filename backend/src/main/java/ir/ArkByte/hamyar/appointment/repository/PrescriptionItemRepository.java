package ir.ArkByte.hamyar.appointment.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import ir.ArkByte.hamyar.appointment.domain.PrescriptionItem;

/**
 * Persistence access for the free-text lines of a prescription.
 *
 * <p>Items are always loaded through their {@link ir.ArkByte.hamyar.appointment.domain.Prescription},
 * and API v2 has no endpoint that addresses an item directly, so no query method is needed.</p>
 */
@Repository
public interface PrescriptionItemRepository extends JpaRepository<PrescriptionItem, Long> {
}
