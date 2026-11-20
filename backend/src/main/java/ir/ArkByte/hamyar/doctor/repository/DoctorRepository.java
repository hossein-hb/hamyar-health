package ir.ArkByte.hamyar.doctor.repository;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import ir.ArkByte.hamyar.doctor.domain.Doctor;
import ir.ArkByte.hamyar.doctor.domain.DoctorVerificationStatus;
import ir.ArkByte.hamyar.doctor.domain.SlotSessionType;

/**
 * Persistence access for {@link Doctor} profiles.
 *
 * <p>Public visibility is always gated on {@code verificationStatus = VERIFIED} (ERD D31):
 * unverified doctors are hidden from search and public profiles.</p>
 */
@Repository
public interface DoctorRepository extends JpaRepository<Doctor, Long> {

    /** API 3.4.7 / 3.4.8 / 3.4.9-3.4.13: the caller's own doctor profile. */
    @EntityGraph(attributePaths = {"user", "specialty"})
    Optional<Doctor> findByUserId(Long userId);

    /** API 3.4.3: public profile, only when verified. */
    @EntityGraph(attributePaths = {"user", "specialty"})
    Optional<Doctor> findByIdAndVerificationStatus(Long id, DoctorVerificationStatus verificationStatus);

    /** API 3.1.1: {@code 409 BIZ-001} when the license number is already registered. */
    boolean existsByLicenseNumber(String licenseNumber);

    /** API 3.7.1: moderation queue for one verification status. */
    @EntityGraph(attributePaths = {"user", "specialty"})
    Page<Doctor> findByVerificationStatus(DoctorVerificationStatus verificationStatus, Pageable pageable);

    /**
     * API 3.4.2: verified doctors matching the optional filters.
     *
     * <p>{@code sessionType} matches doctors that currently publish an open future slot of that
     * type; a {@code BOTH} slot satisfies either request. The service maps the requested
     * {@code ConsultationType} to the matching {@code SlotSessionType}. {@code date} matches doctors
     * with an open slot starting inside {@code [dayStart, dayEnd)}; the service converts the
     * requested {@code LocalDate} into that window. Pass {@code null} to disable a filter.</p>
     */
    @EntityGraph(attributePaths = {"user", "specialty", "address", "address.city",
            "address.city.province"})
    @Query("""
            select d
              from Doctor d
             where d.verificationStatus = ir.ArkByte.hamyar.doctor.domain.DoctorVerificationStatus.VERIFIED
               and (:specialtyId is null or d.specialty.id = :specialtyId)
               and (:name is null or lower(d.user.fullName) like lower(concat('%', :name, '%')))
               and (:provinceId is null or d.address.city.province.id = :provinceId)
               and (:cityId is null or d.address.city.id = :cityId)
               and (:districtKey is null or d.address.districtKey = :districtKey)
               and (:sessionType is null or exists (
                        select s.id
                          from AvailabilitySlot s
                         where s.doctor = d
                           and s.isOpen = true
                           and s.startAt > :now
                           and (s.sessionType = :sessionType
                                or s.sessionType = ir.ArkByte.hamyar.doctor.domain.SlotSessionType.BOTH)))
               and (:dayStart is null or exists (
                        select ds.id
                          from AvailabilitySlot ds
                         where ds.doctor = d
                           and ds.isOpen = true
                           and ds.startAt >= :dayStart
                           and ds.startAt < :dayEnd))
            """)
    Page<Doctor> searchVerified(@Param("specialtyId") Integer specialtyId,
                                @Param("sessionType") SlotSessionType sessionType,
                                @Param("name") String name,
                                @Param("dayStart") Instant dayStart,
                                @Param("dayEnd") Instant dayEnd,
                                @Param("provinceId") Long provinceId,
                                @Param("cityId") Long cityId,
                                @Param("districtKey") String districtKey,
                                @Param("now") Instant now,
                                Pageable pageable);

    /**
     * Districts a patient can pick for a city (phase 3.5): distinct, over the addresses of verified
     * doctors only, alphabetically ordered.
     */
    @Query("""
            select distinct d.address.district
              from Doctor d
             where d.verificationStatus = :status
               and d.address.city.id = :cityId
               and d.address.district is not null
             order by d.address.district
            """)
    List<String> findDistrictsOfVerifiedDoctors(@Param("cityId") Long cityId,
                                                @Param("status") DoctorVerificationStatus status);

    /**
     * API 3.4.6: verified doctors with coordinates, at least one open future {@code IN_PERSON} or
     * {@code BOTH} slot, inside the radius and sorted by distance (ERD D17).
     *
     * <p>Distance is the haversine great-circle distance in kilometres. The caller supplies a
     * WGS-84 bounding box for {@code minLat/maxLat/minLng/maxLng} (cheap index-friendly range
     * filter) and the exact {@code radiusKm} filter is applied here.</p>
     */
    @EntityGraph(attributePaths = {"user", "specialty"})
    @Query("""
            select d
              from Doctor d
             where d.verificationStatus = ir.ArkByte.hamyar.doctor.domain.DoctorVerificationStatus.VERIFIED
               and d.latitude is not null
               and d.longitude is not null
               and d.latitude between :minLat and :maxLat
               and d.longitude between :minLng and :maxLng
               and exists (
                        select s.id
                          from AvailabilitySlot s
                         where s.doctor = d
                           and s.isOpen = true
                           and s.startAt > :now
                           and (s.sessionType = ir.ArkByte.hamyar.doctor.domain.SlotSessionType.IN_PERSON
                                or s.sessionType = ir.ArkByte.hamyar.doctor.domain.SlotSessionType.BOTH))
               and (6371 * 2 * asin(sqrt(
                        power(sin(radians(d.latitude - :lat) / 2), 2)
                        + cos(radians(:lat)) * cos(radians(d.latitude))
                          * power(sin(radians(d.longitude - :lng) / 2), 2)))) <= :radiusKm
             order by (6371 * 2 * asin(sqrt(
                        power(sin(radians(d.latitude - :lat) / 2), 2)
                        + cos(radians(:lat)) * cos(radians(d.latitude))
                          * power(sin(radians(d.longitude - :lng) / 2), 2)))) asc
            """)
    List<Doctor> findNearbyVerified(@Param("lat") Double lat,
                                    @Param("lng") Double lng,
                                    @Param("minLat") BigDecimal minLat,
                                    @Param("maxLat") BigDecimal maxLat,
                                    @Param("minLng") BigDecimal minLng,
                                    @Param("maxLng") BigDecimal maxLng,
                                    @Param("radiusKm") Double radiusKm,
                                    @Param("now") Instant now);
}
