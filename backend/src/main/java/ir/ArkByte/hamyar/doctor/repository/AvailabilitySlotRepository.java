package ir.ArkByte.hamyar.doctor.repository;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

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
public interface AvailabilitySlotRepository extends JpaRepository<AvailabilitySlot, Long> {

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
     * API 3.4.4: open future slots of one doctor inside the optional window. A {@code BOTH} slot
     * matches any requested session type; pass {@code null} to disable a filter. The service maps
     * the requested {@code ConsultationType} to the matching {@code SlotSessionType}.
     */
    @Query("""
            select s
              from AvailabilitySlot s
             where s.doctor.id = :doctorId
               and s.isOpen = true
               and s.startAt > :now
               and (:from is null or s.startAt >= :from)
               and (:to is null or s.startAt < :to)
               and (:sessionType is null
                    or s.sessionType = :sessionType
                    or s.sessionType = ir.ArkByte.hamyar.doctor.domain.SlotSessionType.BOTH)
             order by s.startAt asc
            """)
    List<AvailabilitySlot> findOpenSlots(@Param("doctorId") Long doctorId,
                                         @Param("from") Instant from,
                                         @Param("to") Instant to,
                                         @Param("sessionType") SlotSessionType sessionType,
                                         @Param("now") Instant now);

    /**
     * API 3.4.11: own slots in the optional window, including closed ones unless {@code onlyOpen}.
     */
    @Query("""
            select s
              from AvailabilitySlot s
             where s.doctor.id = :doctorId
               and (:from is null or s.startAt >= :from)
               and (:to is null or s.startAt < :to)
               and (:onlyOpen = false or s.isOpen = true)
             order by s.startAt asc
            """)
    List<AvailabilitySlot> findOwnSlots(@Param("doctorId") Long doctorId,
                                        @Param("from") Instant from,
                                        @Param("to") Instant to,
                                        @Param("onlyOpen") boolean onlyOpen);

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
