package ir.ArkByte.hamyar.appointment.repository;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import ir.ArkByte.hamyar.appointment.domain.VirtualSession;

/**
 * Persistence access for the 1:1 {@link VirtualSession} of a virtual appointment (ERD D21).
 */
@Repository
public interface VirtualSessionRepository extends JpaRepository<VirtualSession, Long> {

    /**
     * API 3.5.6 / 3.5.7 / 3.5.9: read, cancel or complete the session of one appointment
     * ({@code uq_vsessions_appointment} guarantees a single row).
     */
    Optional<VirtualSession> findByAppointmentId(Long appointmentId);
}
