package ir.ArkByte.hamyar.doctor.repository;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import ir.ArkByte.hamyar.appointment.domain.AppointmentStatus;
import ir.ArkByte.hamyar.doctor.domain.AvailabilitySlot;
import ir.ArkByte.hamyar.doctor.domain.SlotSessionType;
import jakarta.persistence.LockModeType;

/**
 * Persistence access for published {@link AvailabilitySlot} windows.
 *
 * <p>Double booking is finally prevented by the database ({@code uq_appt_active_slot} plus the
 * exclusion constraints exercised in {@code db/verify/002_concurrency_*}); the application still
 * serialises booking on the slot row through {@link #findByIdForUpdate(Long)} so that a lost race
 * surfaces as a business conflict instead of a constraint violation.</p>
 */
@Repository
public interface AvailabilitySlotRepository extends JpaRepository<AvailabilitySlot, Long>,
        JpaSpecificationExecutor<AvailabilitySlot> {

    /**
     * Public and own slot lists, built from {@code AvailabilitySlotSpecifications} (API 3.4.4 and
     * 3.4.11); callers pass {@code Sort.by("startAt")} for the documented ordering.
     */
    @Override
    List<AvailabilitySlot> findAll(Specification<AvailabilitySlot> spec, Sort sort);

    /**
     * Booking critical section: locks the slot row {@code FOR UPDATE} so concurrent bookings of the
     * same slot are serialised before the appointment is inserted (API 3.5.2, 3.6.4).
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select s from AvailabilitySlot s where s.id = :id")
    Optional<AvailabilitySlot> findByIdForUpdate(@Param("id") Long id);

    /** API 3.4.12 / 3.4.13: edit or delete a slot the calling doctor owns. */
    Optional<AvailabilitySlot> findByIdAndDoctorUserId(Long id, Long userId);

    /**
     * Slot edit critical section: locks the owned slot row {@code FOR UPDATE} before the slot's
     * due holds are expired or any field changes, so a concurrent booking of the same slot is
     * serialised with the edit.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select s from AvailabilitySlot s where s.id = :id and s.doctor.user.id = :userId")
    Optional<AvailabilitySlot> findByIdAndDoctorUserIdForUpdate(@Param("id") Long id,
                                                                @Param("userId") Long userId);

    /**
     * API 3.4.5: earliest open future slot of any of the given types. Callers pass a
     * {@code PageRequest.of(0, 1)} and keep the first element (an empty list means 204).
     */
    @Query("""
            select s
              from AvailabilitySlot s
             where s.doctor.id = :doctorId
               and s.isOpen = true
               and s.startAt > :now
               and s.sessionType in :sessionTypes
             order by s.startAt asc
            """)
    List<AvailabilitySlot> findNextOpen(@Param("doctorId") Long doctorId,
                                        @Param("now") Instant now,
                                        @Param("sessionTypes") Collection<SlotSessionType> sessionTypes,
                                        Pageable pageable);

    /**
     * API 3.4.2: earliest bookable window of every given doctor in one query, so the doctor list
     * does not run one query per row. "Bookable" is the same rule as {@code SlotStatus.AVAILABLE}:
     * open, in the future and without an active appointment passed by the caller.
     */
    @Query("""
            select s.doctor.id as doctorId, min(s.startAt) as firstStart
              from AvailabilitySlot s
             where s.doctor.id in :doctorIds
               and s.isOpen = true
               and s.startAt > :now
               and not exists (
                     select a.id from Appointment a
                      where a.slot = s
                        and a.status in :activeStatuses
                        and (a.status <> ir.ArkByte.hamyar.appointment.domain.AppointmentStatus.PENDING_PAYMENT
                             or a.paymentExpiresAt > :now))
             group by s.doctor.id
            """)
    List<FirstAvailableSlot> findFirstAvailableSlots(@Param("doctorIds") Collection<Long> doctorIds,
                                                     @Param("now") Instant now,
                                                     @Param("activeStatuses") Collection<AppointmentStatus> activeStatuses);

    /** Row of {@link #findFirstAvailableSlots(Long, Instant, Collection)}: doctor id and its earliest free start. */
    interface FirstAvailableSlot {

        Long getDoctorId();

        Instant getFirstStart();
    }

    /**
     * API 3.4.9: {@code 409 BIZ-003} when the new window overlaps one of the doctor's open slots.
     */
    @Query("""
            select case when count(s) > 0 then true else false end
              from AvailabilitySlot s
             where s.doctor.id = :doctorId
               and s.isOpen = true
               and s.startAt < :endAt
               and s.endAt > :startAt
            """)
    boolean existsOpenOverlapping(@Param("doctorId") Long doctorId,
                                  @Param("startAt") Instant startAt,
                                  @Param("endAt") Instant endAt);

    /**
     * API 3.4.10: every slot of the doctor overlapping the generated bulk range, so the service can
     * skip conflicting candidate windows and report {@code skippedConflicts}.
     */
    @Query("""
            select s
              from AvailabilitySlot s
             where s.doctor.id = :doctorId
               and s.startAt < :rangeEnd
               and s.endAt > :rangeStart
             order by s.startAt asc
            """)
    List<AvailabilitySlot> findOverlapping(@Param("doctorId") Long doctorId,
                                           @Param("rangeStart") Instant rangeStart,
                                           @Param("rangeEnd") Instant rangeEnd);
}
