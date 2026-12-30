package ir.ArkByte.hamyar.appointment.repository;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.Lock;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import ir.ArkByte.hamyar.appointment.domain.Appointment;
import ir.ArkByte.hamyar.appointment.domain.AppointmentStatus;

/**
 * Persistence access for {@link Appointment} bookings.
 *
 * <p>Every read used by a request handler is scoped to a party of the appointment, so ownership
 * cannot be bypassed by a client-supplied id.</p>
 */
@Repository
public interface AppointmentRepository extends JpaRepository<Appointment, Long>,
        JpaSpecificationExecutor<Appointment> {

    /** Same fetch graph as the fixed queries, applied to the specification-based search. */
    @Override
    @EntityGraph(attributePaths = {"patient", "doctor", "doctor.user", "doctor.specialty", "slot"})
    Page<Appointment> findAll(Specification<Appointment> spec, Pageable pageable);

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

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select a from Appointment a where a.id = :id and a.patient.id = :patientId")
    Optional<Appointment> findByIdAndPatientIdForUpdate(@Param("id") Long id,
                                                        @Param("patientId") Long patientId);

    /** Doctor-scoped row lock for prescription uploads to the doctor's own appointment. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select a from Appointment a where a.id = :id and a.doctor.user.id = :userId")
    Optional<Appointment> findByIdAndDoctorUserIdForUpdate(@Param("id") Long id,
                                                          @Param("userId") Long userId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select a from Appointment a where a.id = :id")
    Optional<Appointment> findByIdForUpdate(@Param("id") Long id);

    /**
     * Locks one appointment for the scheduler without waiting for another transaction that already
     * holds it (for example a concurrent payment). A skipped row is picked up in a later round.
     */
    @Query(value = "select a.* from appointments a where a.id = :id for update skip locked",
            nativeQuery = true)
    Optional<Appointment> findByIdForUpdateSkipLocked(@Param("id") Long id);

    /** Due unpaid holds in a stable order; each id is processed in its own locked transaction. */
    @Query("""
            select a.id
              from Appointment a
             where a.status = ir.ArkByte.hamyar.appointment.domain.AppointmentStatus.PENDING_PAYMENT
               and a.paymentExpiresAt is not null
               and a.paymentExpiresAt <= :now
             order by a.paymentExpiresAt asc, a.id asc
            """)
    List<Long> findDuePendingPaymentIds(@Param("now") Instant now, Pageable pageable);

    /** Expired holds whose patient has not yet received the expiry notification. */
    @Query("""
            select a.id
              from Appointment a
             where a.status = ir.ArkByte.hamyar.appointment.domain.AppointmentStatus.EXPIRED
               and a.paymentExpiresAt is not null
               and a.paymentExpiryNotifiedAt is null
             order by a.paymentExpiresAt asc, a.id asc
            """)
    List<Long> findExpiredPendingNotificationIds(Pageable pageable);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select a from Appointment a where a.id = :id and (a.patient.id = :userId or a.doctor.user.id = :userId)")
    Optional<Appointment> findByIdForPartyForUpdate(@Param("id") Long id, @Param("userId") Long userId);

    /** API 3.4.13: a slot that is referenced by any appointment cannot be deleted. */
    boolean existsBySlotId(Long slotId);

    /**
     * API 3.5.2 / 3.6.4: the slot is taken when an active appointment references it
     * ({@code 409 BIZ-002}, backed by {@code uq_appt_active_slot}). A {@code PENDING_PAYMENT} hold
     * only keeps the slot busy while its payment deadline is still in the future.
     */
    @Query("""
            select case when count(a) > 0 then true else false end
              from Appointment a
             where a.slot.id = :slotId
               and a.status in :statuses
               and (a.status <> ir.ArkByte.hamyar.appointment.domain.AppointmentStatus.PENDING_PAYMENT
                    or a.paymentExpiresAt > :now)
            """)
    boolean existsActiveBySlotIdAt(@Param("slotId") Long slotId,
                                   @Param("statuses") Collection<AppointmentStatus> statuses,
                                   @Param("now") Instant now);

    /**
     * Candidate ids of due unpaid holds matching any supplied scope, in ascending id order. A null
     * scope is ignored. Used with {@link #lockByIdsInOrder(Collection)} and
     * {@link #expireDueByIds(Collection, Long, Long, Long, Instant)} by the shared expiry protocol.
     */
    @Query("""
            select a.id
              from Appointment a
             where a.status = ir.ArkByte.hamyar.appointment.domain.AppointmentStatus.PENDING_PAYMENT
               and a.paymentExpiresAt is not null
               and a.paymentExpiresAt <= :now
               and ((:slotId is not null and a.slot.id = :slotId)
                    or (:patientId is not null and a.patient.id = :patientId)
                    or (:doctorId is not null and a.doctor.id = :doctorId))
             order by a.id asc
            """)
    List<Long> findExpiryCandidateIds(@Param("slotId") Long slotId,
                                      @Param("patientId") Long patientId,
                                      @Param("doctorId") Long doctorId,
                                      @Param("now") Instant now);

    /**
     * Locks candidate appointment rows in ascending id order and returns their ids. PostgreSQL
     * applies {@code ORDER BY a.id ASC} before {@code FOR UPDATE}, so row lock acquisition follows
     * the same deterministic order for every caller.
     */
    @Query(value = "select a.id from appointments a where a.id in (:ids) "
            + "order by a.id asc for update", nativeQuery = true)
    List<Long> lockByIdsInOrder(@Param("ids") Collection<Long> ids);

    /**
     * Lazy expiry UPDATE restricted to the already locked candidate ids. It rechecks every
     * eligibility predicate under the held locks; idempotent and safe under concurrency.
     */
    @Modifying(flushAutomatically = true)
    @Query("""
            update Appointment a
               set a.status = ir.ArkByte.hamyar.appointment.domain.AppointmentStatus.EXPIRED,
                   a.updatedAt = :now,
                   a.version = a.version + 1
             where a.id in :ids
               and a.status = ir.ArkByte.hamyar.appointment.domain.AppointmentStatus.PENDING_PAYMENT
               and a.paymentExpiresAt is not null
               and a.paymentExpiresAt <= :now
               and ((:slotId is not null and a.slot.id = :slotId)
                    or (:patientId is not null and a.patient.id = :patientId)
                    or (:doctorId is not null and a.doctor.id = :doctorId))
            """)
    int expireDueByIds(@Param("ids") Collection<Long> ids,
                       @Param("slotId") Long slotId,
                       @Param("patientId") Long patientId,
                       @Param("doctorId") Long doctorId,
                       @Param("now") Instant now);

    /**
     * Removes only expired holds of a slot that left no dependent record behind. An expired hold
     * that was ever touched by payment, finance, refund, reminder, session, ticket, proposal,
     * review, document, prescription, notification or reschedule stays in place.
     */
    @Modifying(flushAutomatically = true)
    @Query(value = """
            delete from appointments a
             where a.slot_id = :slotId
               and a.status = 'EXPIRED'
               and not exists (select 1 from reminders r where r.appointment_id = a.id)
               and not exists (select 1 from virtual_sessions v where v.appointment_id = a.id)
               and not exists (select 1 from payments p where p.appointment_id = a.id)
               and not exists (select 1 from payment_allocations pa where pa.appointment_id = a.id)
               and not exists (select 1 from doctor_financial_transactions dft where dft.appointment_id = a.id)
               and not exists (select 1 from platform_financial_transactions pft where pft.appointment_id = a.id)
               and not exists (select 1 from appointment_cancellations c where c.appointment_id = a.id)
               and not exists (select 1 from doctor_reviews dr where dr.appointment_id = a.id)
               and not exists (select 1 from medical_documents md where md.appointment_id = a.id)
               and not exists (select 1 from prescriptions pr where pr.appointment_id = a.id)
               and not exists (select 1 from ticket t where t.appointment_id = a.id)
               and not exists (select 1 from booking_proposals bp where bp.appointment_id = a.id)
               and not exists (select 1 from notifications n where n.entity_type = 'APPOINTMENT' and n.entity_id = a.id)
               and not exists (select 1 from appointments child where child.rescheduled_from_id = a.id)
            """, nativeQuery = true)
    int deleteExpiredForSlot(@Param("slotId") Long slotId);

    /** True when an expired hold of the slot has at least one dependent record and cannot be deleted. */
    @Query(value = """
            select exists (
                select 1 from appointments a
                 where a.slot_id = :slotId
                   and a.status = 'EXPIRED'
                   and (exists (select 1 from reminders r where r.appointment_id = a.id)
                     or exists (select 1 from virtual_sessions v where v.appointment_id = a.id)
                     or exists (select 1 from payments p where p.appointment_id = a.id)
                     or exists (select 1 from payment_allocations pa where pa.appointment_id = a.id)
                     or exists (select 1 from doctor_financial_transactions dft where dft.appointment_id = a.id)
                     or exists (select 1 from platform_financial_transactions pft where pft.appointment_id = a.id)
                     or exists (select 1 from appointment_cancellations c where c.appointment_id = a.id)
                     or exists (select 1 from doctor_reviews dr where dr.appointment_id = a.id)
                     or exists (select 1 from medical_documents md where md.appointment_id = a.id)
                     or exists (select 1 from prescriptions pr where pr.appointment_id = a.id)
                     or exists (select 1 from ticket t where t.appointment_id = a.id)
                     or exists (select 1 from booking_proposals bp where bp.appointment_id = a.id)
                     or exists (select 1 from notifications n where n.entity_type = 'APPOINTMENT' and n.entity_id = a.id)
                     or exists (select 1 from appointments child where child.rescheduled_from_id = a.id))
            )
            """, nativeQuery = true)
    boolean existsDependentExpiredForSlot(@Param("slotId") Long slotId);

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
