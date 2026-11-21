package ir.ArkByte.hamyar.doctor.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import ir.ArkByte.hamyar.doctor.domain.SessionType;

/**
 * Persistence access for the immutable {@code session_types} reference table.
 *
 * <p>API v2 resolves session types through the {@code SlotSessionType} and
 * {@code ConsultationType} enums; no endpoint reads this lookup table directly, so the inherited
 * CRUD surface is intentionally the whole contract.</p>
 */
@Repository
public interface SessionTypeRepository extends JpaRepository<SessionType, String> {
}
