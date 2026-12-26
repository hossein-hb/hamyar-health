package ir.ArkByte.hamyar.appointment.repository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import ir.ArkByte.hamyar.appointment.domain.AppointmentStatus;
import ir.ArkByte.hamyar.appointment.domain.ConsultationType;
import ir.ArkByte.hamyar.appointment.domain.VirtualSession;
import ir.ArkByte.hamyar.appointment.domain.VirtualSessionStatus;
import jakarta.persistence.LockModeType;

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

    /**
     * The session row, locked for update (P2-04).
     *
     * <p>Participant JOIN and LEAVE events of one visit take this lock first, so their connection
     * rows are written one at a time and two workers cannot both insert the same connection.</p>
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select s from VirtualSession s where s.id = :id")
    Optional<VirtualSession> findByIdForUpdate(@Param("id") Long id);

    /**
     * The session row of one appointment, locked for update.
     *
     * <p>The caller locks the appointment row first (see {@code FallbackLinkService}), so the
     * lock order stays appointment then session.</p>
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select s from VirtualSession s where s.appointment.id = :appointmentId")
    Optional<VirtualSession> findByAppointmentIdForUpdate(@Param("appointmentId") Long appointmentId);

    /**
     * The session with its appointment and the two parties of that appointment (P2-06).
     *
     * <p>One query fetches the appointment, its doctor, the doctor's user and its patient, so the
     * identity resolver reads the authoritative ids without a lazy load per row. The session is not
     * locked: the caller already holds the lock of the visit.</p>
     */
    @Query("""
            select s
              from VirtualSession s
              join fetch s.appointment a
              join fetch a.doctor d
              join fetch d.user
              join fetch a.patient
             where s.id = :id
            """)
    Optional<VirtualSession> findWithParticipantsById(@Param("id") Long id);

    /**
     * Ids of the sessions whose current room is exactly the given meeting URL (P2-03).
     *
     * <p>The room of an appointment is the meeting link of its slot, so equality of the whole URL is
     * the identity: no prefix, substring or fuzzy match takes part. Only a virtual session of an
     * appointment that still owns its room is returned, and a cancelled session is excluded. The
     * result is a list on purpose: a pre-existing installation can hold duplicate links, and the
     * caller must refuse to bind when more than one session answers.</p>
     */
    @Query("""
            select s.id
              from VirtualSession s
             where s.appointment.slot.meetingUrl = :meetingUrl
               and s.appointment.sessionType = :sessionType
               and s.appointment.status in :appointmentStatuses
               and s.status <> :cancelledStatus
            """)
    List<Long> findBindableIdsByMeetingUrl(
            @Param("meetingUrl") String meetingUrl,
            @Param("sessionType") ConsultationType sessionType,
            @Param("appointmentStatuses") Collection<AppointmentStatus> appointmentStatuses,
            @Param("cancelledStatus") VirtualSessionStatus cancelledStatus);
}
