package ir.ArkByte.hamyar.appointment.service;

import java.time.Instant;
import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import ir.ArkByte.hamyar.appointment.repository.AppointmentRepository;

/**
 * Shared lazy expiry protocol for due {@code PENDING_PAYMENT} holds.
 *
 * <p>Every synchronous expiry caller uses one union of scopes: select all due candidate ids first,
 * lock those rows in ascending id order with one {@code SELECT ... FOR UPDATE}, then run one expiry
 * UPDATE restricted to the locked ids that rechecks every eligibility predicate. Because every
 * caller locks in the same order, overlapping candidate sets cannot form a lock-order cycle.</p>
 *
 * <p>The method joins the caller's transaction ({@link Propagation#MANDATORY}) so the existing
 * atomicity of booking, rescheduling, slot editing and proposal updates does not change.</p>
 */
@Service
public class AppointmentExpiryLockService {

    private final AppointmentRepository appointmentRepository;

    public AppointmentExpiryLockService(AppointmentRepository appointmentRepository) {
        this.appointmentRepository = appointmentRepository;
    }

    /**
     * Expires due holds that match any supplied scope. A null scope is ignored; at least one scope
     * should be present. Returns the number of rows moved to {@code EXPIRED}.
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public int expireDue(Long slotId, Long patientId, Long doctorId, Instant now) {
        if (now == null || (slotId == null && patientId == null && doctorId == null)) {
            return 0;
        }
        List<Long> candidateIds = appointmentRepository.findExpiryCandidateIds(
                slotId, patientId, doctorId, now);
        if (candidateIds.isEmpty()) {
            return 0;
        }
        List<Long> lockedIds = appointmentRepository.lockByIdsInOrder(candidateIds);
        if (lockedIds.isEmpty()) {
            return 0;
        }
        return appointmentRepository.expireDueByIds(lockedIds, slotId, patientId, doctorId, now);
    }
}
