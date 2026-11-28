package ir.ArkByte.hamyar.appointment.repository;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import ir.ArkByte.hamyar.appointment.domain.Appointment;
import ir.ArkByte.hamyar.appointment.domain.AppointmentStatus;
import ir.ArkByte.hamyar.appointment.domain.ConsultationType;

/**
 * Persistence access for {@link Appointment} bookings.
 *
 * <p>Every read used by a request handler is scoped to a party of the appointment, so ownership
 * cannot be bypassed by a client-supplied id.</p>
 */
@Repository
public interface AppointmentRepository extends JpaRepository<Appointment, Long> {

    /** API 3.5.4 / 3.5.9 / 3.5.10: the caller is the patient or the appointment's doctor. */
    @EntityGraph(attributePaths = {"patient", "doctor", "doctor.user", "doctor.specialty", "slot"})
    @Query("""
            select a
              from Appointment a
             where a.id = :id
               and (a.patient.id = :userId or a.doctor.user.id = :userId)
            """)
    Optional<Appointment> findByIdForParty(@Param("id") Long id, @Param("userId") Long userId);

    /**
     * API 3.5.8 / 3.5.11 / 4.3.2: patient-scoped mutations (assessment sharing, reminder offsets,
     * review creation).
     */
    @EntityGraph(attributePaths = {"patient", "doctor", "doctor.user", "doctor.specialty", "slot"})
    Optional<Appointment> findByIdAndPatientId(Long id, Long patientId);

    /** API 3.4.15 / 3.5.7-3.5.10: doctor-only access to one of their appointments. */
    @EntityGraph(attributePaths = {"patient", "doctor", "doctor.user", "doctor.specialty", "slot"})
    @Query("""
            select a
              from Appointment a
             where a.id = :id
               and a.doctor.user.id = :userId
            """)
    Optional<Appointment> findByIdAndDoctorUserId(@Param("id") Long id, @Param("userId") Long userId);

    /**
     * API 3.5.3: own appointments with the documented filter recipes ({@code status} may be a
     * comma-separated list; {@code from}/{@code to} filter on {@code startAt}). Pass {@code null}
     * to disable a filter.
     */
    @EntityGraph(attributePaths = {"patient", "doctor", "doctor.user", "doctor.specialty", "slot"})
    @Query("""
            select a
              from Appointment a
             where a.patient.id = :userId
               and (:statuses is null or a.status in :statuses)
               and (:from is null or a.startAt >= :from)
               and (:to is null or a.startAt < :to)
            """)
    Page<Appointment> findPatientAppointments(@Param("userId") Long userId,
                                              @Param("statuses") Collection<AppointmentStatus> statuses,
                                              @Param("from") Instant from,
                                              @Param("to") Instant to,
                                              Pageable pageable);

    /**
     * API 3.4.14: a doctor's appointments filtered by status, session type and day. The service
     * converts the requested date into the {@code [dayStart, dayEnd)} window; pass {@code null} to
     * disable a filter.
     */
    @EntityGraph(attributePaths = {"patient", "doctor", "doctor.user", "doctor.specialty", "slot"})
    @Query("""
            select a
              from Appointment a
             where a.doctor.id = :doctorId
               and (:status is null or a.status = :status)
               and (:sessionType is null or a.sessionType = :sessionType)
               and (:dayStart is null or (a.startAt >= :dayStart and a.startAt < :dayEnd))
            """)
    Page<Appointment> findDoctorAppointments(@Param("doctorId") Long doctorId,
                                             @Param("status") AppointmentStatus status,
                                             @Param("sessionType") ConsultationType sessionType,
                                             @Param("dayStart") Instant dayStart,
                                             @Param("dayEnd") Instant dayEnd,
                                             Pageable pageable);

    /** API 3.4.13: a slot that is referenced by any appointment cannot be deleted. */
    boolean existsBySlotId(Long slotId);

    /**
     * API 3.5.2 / 3.6.4: the slot is taken when a non-cancelled appointment references it
     * ({@code 409 BIZ-002}, backed by {@code uq_appt_active_slot}).
     */
    boolean existsBySlotIdAndStatusIn(Long slotId, Collection<AppointmentStatus> statuses);

    /**
     * API 3.5.2: the patient must not already hold another overlapping booking, even with a
     * different doctor (the patient overlap exclusion constraint in the database).
     */
    @Query("""
            select case when count(a) > 0 then true else false end
              from Appointment a
             where a.patient.id = :patientId
               and a.status in :statuses
               and a.startAt < :endAt
               and a.endAt > :startAt
            """)
    boolean existsPatientOverlap(@Param("patientId") Long patientId,
                                 @Param("statuses") Collection<AppointmentStatus> statuses,
                                 @Param("startAt") Instant startAt,
                                 @Param("endAt") Instant endAt);

    /**
     * Future appointments of one patient: the rows whose reminder must follow the patient's
     * lead-time preference (API 2.1.8).
     */
    @EntityGraph(attributePaths = {"patient", "doctor", "doctor.user"})
    @Query("""
            select a
              from Appointment a
             where a.patient.id = :patientId
               and a.status in :statuses
               and a.startAt > :now
             order by a.startAt asc
            """)
    List<Appointment> findUpcomingForPatient(@Param("patientId") Long patientId,
                                             @Param("statuses") Collection<AppointmentStatus> statuses,
                                             @Param("now") Instant now);

    /** API 4.3.1: the appointment section of the personal data export. */
    @EntityGraph(attributePaths = {"patient", "doctor", "doctor.user", "doctor.specialty", "slot"})
    List<Appointment> findByPatientIdOrderByStartAtDesc(Long patientId);
}
