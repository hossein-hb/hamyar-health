package ir.ArkByte.hamyar.doctor.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import ir.ArkByte.hamyar.appointment.domain.AppointmentStatus;
import ir.ArkByte.hamyar.appointment.repository.DoctorReviewRepository;
import ir.ArkByte.hamyar.audit.service.AuditService;
import ir.ArkByte.hamyar.common.exception.BusinessRuleViolationException;
import ir.ArkByte.hamyar.common.exception.FieldErrorResponse;
import ir.ArkByte.hamyar.common.exception.FieldValidationException;
import ir.ArkByte.hamyar.common.exception.ForbiddenOperationException;
import ir.ArkByte.hamyar.common.exception.ResourceNotFoundException;
import ir.ArkByte.hamyar.common.mapper.PageMapper;
import ir.ArkByte.hamyar.common.web.PageResponse;
import ir.ArkByte.hamyar.doctor.api.dto.DoctorNearbyParams;
import ir.ArkByte.hamyar.doctor.api.dto.DoctorPricingRequest;
import ir.ArkByte.hamyar.doctor.api.dto.DoctorPricingResponse;
import ir.ArkByte.hamyar.doctor.api.dto.DoctorOwnProfileResponse;
import ir.ArkByte.hamyar.doctor.api.dto.DoctorProfileResponse;
import ir.ArkByte.hamyar.doctor.api.dto.DoctorSearchParams;
import ir.ArkByte.hamyar.doctor.api.dto.UpdateDoctorProfileRequest;
import ir.ArkByte.hamyar.doctor.config.PricingProperties;
import ir.ArkByte.hamyar.doctor.domain.Doctor;
import ir.ArkByte.hamyar.doctor.domain.DoctorVerificationStatus;
import ir.ArkByte.hamyar.doctor.domain.Specialty;
import ir.ArkByte.hamyar.doctor.mapper.DoctorMapper;
import ir.ArkByte.hamyar.doctor.repository.AvailabilitySlotRepository;
import ir.ArkByte.hamyar.doctor.repository.DoctorRepository;
import ir.ArkByte.hamyar.doctor.repository.DoctorSpecifications;
import ir.ArkByte.hamyar.doctor.repository.SpecialtyRepository;
import ir.ArkByte.hamyar.location.domain.Address;
import ir.ArkByte.hamyar.location.service.AddressService;

/**
 * Doctor discovery and self-service profile (Sprint 3: 3.4.1-3.4.3, 3.4.6-3.4.8; FR-03).
 *
 * <p>Public reads are always gated on {@code VERIFIED} (ERD D31); a pending or rejected doctor is
 * therefore indistinguishable from a missing one, which is exactly the 404 the contract wants.</p>
 */
@Service
@Transactional(readOnly = true)
public class DoctorService {

    /** A window is taken while one of these statuses holds it (same rule as the booking check). */
    private static final List<AppointmentStatus> ACTIVE_STATUSES =
            List.of(AppointmentStatus.PENDING, AppointmentStatus.CONFIRMED,
                    AppointmentStatus.PENDING_PAYMENT);

    private static final double EARTH_RADIUS_KM = 6371;
    static final int MAX_NEARBY_RESULTS = 50;
    private static final int DEFAULT_RADIUS_KM = 10;
    private static final int MAX_RADIUS_KM = 100;

    private final DoctorRepository doctorRepository;
    private final AvailabilitySlotRepository slotRepository;
    private final SpecialtyRepository specialtyRepository;
    private final DoctorReviewRepository doctorReviewRepository;
    private final DoctorMapper doctorMapper;
    private final AddressService addressService;
    private final PricingProperties pricingProperties;
    private final AuditService auditService;
    private final Clock clock;
    private final ZoneId zone;

    public DoctorService(DoctorRepository doctorRepository, AvailabilitySlotRepository slotRepository,
                         SpecialtyRepository specialtyRepository,
                         DoctorReviewRepository doctorReviewRepository, DoctorMapper doctorMapper,
                         AddressService addressService, PricingProperties pricingProperties,
                         AuditService auditService, Clock clock, ZoneId zone) {
        this.doctorRepository = doctorRepository;
        this.slotRepository = slotRepository;
        this.specialtyRepository = specialtyRepository;
        this.doctorReviewRepository = doctorReviewRepository;
        this.doctorMapper = doctorMapper;
        this.addressService = addressService;
        this.pricingProperties = pricingProperties;
        this.auditService = auditService;
        this.clock = clock;
        this.zone = zone;
    }

    /** Sprint 3: GET /doctors - VERIFIED doctors filtered by specialty, session type, name and day. */
    public PageResponse<DoctorProfileResponse> search(DoctorSearchParams params, Pageable pageable) {
        DoctorSearchParams filters = params == null
                ? new DoctorSearchParams(null, null, null, null, null, null, null) : params;
        LocalDate day = filters.date();
        Instant dayStart = day == null ? null : day.atStartOfDay(zone).toInstant();
        Instant dayEnd = day == null ? null : day.plusDays(1).atStartOfDay(zone).toInstant();
        String name = filters.name() == null || filters.name().isBlank() ? null : filters.name().trim();

        Page<Doctor> page = doctorRepository.findAll(DoctorSpecifications.verified(
                filters.specialtyId(), SlotTypes.of(filters.sessionType()), name, dayStart, dayEnd,
                filters.provinceId(), filters.cityId(), Address.keyOf(filters.district()),
                clock.instant()), pageable);
        Map<Long, Rating> ratings = ratingsFor(page.getContent());
        Map<Long, Instant> firstAvailable = firstAvailableFor(page.getContent());
        return PageMapper.toPageResponse(page, doctor -> toProfile(doctor, null,
                ratings.getOrDefault(doctor.getId(), Rating.NONE),
                firstAvailable.get(doctor.getId())));
    }

    /** Sprint 3: GET /doctors/{id} - public profile of a VERIFIED doctor. */
    public DoctorProfileResponse publicProfile(Long doctorId) {
        Doctor doctor = doctorRepository.findByIdAndVerificationStatus(doctorId,
                        DoctorVerificationStatus.VERIFIED)
                .orElseThrow(() -> new ResourceNotFoundException("پزشک یافت نشد"));
        return toProfile(doctor, null, ratingOf(doctorId),
                firstAvailableFor(List.of(doctor)).get(doctorId));
    }

    /**
     * Sprint 3: GET /doctors/nearby - VERIFIED doctors with an open in-person slot inside the
     * radius, ordered by distance.
     *
     * <p>The repository applies the exact haversine filter; the service only supplies the
     * index-friendly bounding box and the distance shown in the response.</p>
     */
    public PageResponse<DoctorProfileResponse> nearby(DoctorNearbyParams params, Pageable pageable) {
        if (params == null || params.lat() == null || params.lng() == null) {
            throw new BusinessRuleViolationException("مختصات جغرافیایی لازم است");
        }
        double latitude = params.lat().doubleValue();
        double longitude = params.lng().doubleValue();
        if (latitude < -90 || latitude > 90 || longitude < -180 || longitude > 180) {
            throw new BusinessRuleViolationException("مختصات جغرافیایی معتبر نیست");
        }
        int radiusKm = params.radiusKm() == null ? DEFAULT_RADIUS_KM : params.radiusKm();
        if (radiusKm < 1 || radiusKm > MAX_RADIUS_KM) {
            throw new BusinessRuleViolationException("شعاع جست‌وجو باید بین ۱ و ۱۰۰ کیلومتر باشد");
        }

        double angularRadius = radiusKm / EARTH_RADIUS_KM;
        double latitudeDelta = Math.toDegrees(angularRadius);
        double minLatitude = Math.max(latitude - latitudeDelta, -90);
        double maxLatitude = Math.min(latitude + latitudeDelta, 90);
        boolean allLongitudes = minLatitude <= -90 || maxLatitude >= 90;
        double longitudeDelta = allLongitudes ? 180 : Math.toDegrees(Math.asin(
            Math.sin(angularRadius) / Math.cos(Math.toRadians(latitude))));
        BigDecimal minLongitude = allLongitudes ? BigDecimal.valueOf(-180)
            : floorDegrees(wrapLongitude(longitude - longitudeDelta));
        BigDecimal maxLongitude = allLongitudes ? BigDecimal.valueOf(180)
            : ceilDegrees(wrapLongitude(longitude + longitudeDelta));

        List<Doctor> doctors = doctorRepository.findNearbyVerified(latitude, longitude,
            floorDegrees(minLatitude), ceilDegrees(maxLatitude), minLongitude, maxLongitude,
            (double) radiusKm, clock.instant(), PageRequest.of(0, MAX_NEARBY_RESULTS));

        Map<Long, Rating> ratings = ratingsFor(doctors);
        Map<Long, Instant> firstAvailable = firstAvailableFor(doctors);
        List<DoctorProfileResponse> all = doctors.stream()
                .map(doctor -> toProfile(doctor, distanceKm(latitude, longitude, doctor),
                        ratings.getOrDefault(doctor.getId(), Rating.NONE),
                        firstAvailable.get(doctor.getId())))
                .toList();
        int pageNumber = pageable.getPageNumber();
        int pageSize = pageable.getPageSize();
        int totalElements = all.size();
        int totalPages = (totalElements + pageSize - 1) / pageSize;
        int fromIndex = pageNumber * pageSize;
        List<DoctorProfileResponse> content = fromIndex >= totalElements
                ? List.of()
                : all.subList(fromIndex, Math.min(fromIndex + pageSize, totalElements));
        return new PageResponse<>(content, pageNumber, pageSize, totalElements, totalPages);
    }

    /** Sprint 3: GET /doctors/me/profile - own profile including the verification state. */
    public DoctorOwnProfileResponse ownProfile(Long userId) {
        Doctor doctor = ownDoctor(userId);
        Rating rating = ratingOf(doctor.getId());
        return doctorMapper.toOwnProfile(doctor, rating.average(), rating.count(), null);
    }

    /**
     * Sprint 3: PUT /doctors/me/profile - permanently disabled.
     *
     * <p>The registered doctor profile (name, specialty, license, bio, clinic address and
     * coordinates) is immutable after registration; only an administrator may change it. The
     * route stays mapped so existing clients get a clear 403 instead of a 404/405.</p>
     */
    @Transactional
    public DoctorOwnProfileResponse updateOwnProfile(Long userId, UpdateDoctorProfileRequest request) {
        throw new ForbiddenOperationException(
                "اطلاعات پروفایل پزشک پس از ثبت قابل ویرایش نیست و توسط سامانه مدیریت می‌شود");
    }

    @Transactional
    public DoctorPricingResponse updatePricing(Long userId, DoctorPricingRequest request) {
        Doctor doctor = ownDoctor(userId);
        validatePricing(request);
        auditService.recordActor(userId);
        doctorMapper.applyPricing(doctor, request);
        return toPricing(doctorRepository.save(doctor));
    }

    public DoctorPricingResponse ownPricing(Long userId) {
        return toPricing(ownDoctor(userId));
    }

    private DoctorPricingResponse toPricing(Doctor doctor) {
        return doctorMapper.toPricing(doctor, pricingProperties.getMinFeeToman(),
                pricingProperties.getMaxFeeToman());
    }

    /** Validates both fees and reports every rejected field in one 422 VAL-010 response. */
    private void validatePricing(DoctorPricingRequest request) {
        List<FieldErrorResponse> errors = new ArrayList<>();
        validateFee(errors, "inPersonFee", request.inPersonFee());
        validateFee(errors, "virtualFee", request.virtualFee());
        if (!errors.isEmpty()) {
            throw new FieldValidationException(errors);
        }
    }

    private void validateFee(List<FieldErrorResponse> errors, String field, BigDecimal fee) {
        if (fee == null) {
            return;
        }
        if (fee.stripTrailingZeros().scale() > 0) {
            errors.add(new FieldErrorResponse(field, "مبلغ تعرفه باید عدد صحیح تومان باشد"));
            return;
        }
        BigDecimal min = pricingProperties.getMinFeeToman();
        BigDecimal max = pricingProperties.getMaxFeeToman();
        if (fee.compareTo(min) < 0 || fee.compareTo(max) > 0) {
            errors.add(new FieldErrorResponse(field,
                    "مبلغ تعرفه باید بین " + plain(min) + " و " + plain(max) + " تومان باشد"));
        }
    }

    private static String plain(BigDecimal value) {
        return value.stripTrailingZeros().toPlainString();
    }

    /**
     * The caller's doctor profile, whatever its verification state (ERD D31). Pricing is allowed
     * before admin verification so a doctor can prepare fees while the profile is pending.
     */
    Doctor ownDoctor(Long userId) {
        return doctorRepository.findByUserId(userId)
                .orElseThrow(() -> new ResourceNotFoundException("پروفایل پزشک یافت نشد"));
    }

    /**
     * Approved-review average and count, or nulls when the doctor has no approved review; the
     * public DTO marks both fields optional (ERD D18).
     */
    private Rating ratingOf(Long doctorId) {
        return ratingOf(doctorReviewRepository.summarizeApproved(doctorId));
    }

    private Map<Long, Rating> ratingsFor(List<Doctor> doctors) {
        if (doctors.isEmpty()) {
            return Map.of();
        }
        List<Long> doctorIds = doctors.stream().map(Doctor::getId).distinct().toList();
        Map<Long, Rating> ratings = new HashMap<>();
        for (DoctorReviewRepository.RatingSummaryByDoctor summary
                : doctorReviewRepository.summarizeApprovedForDoctors(doctorIds)) {
            ratings.put(summary.getDoctorId(), ratingOf(summary));
        }
        return ratings;
    }

    private Rating ratingOf(DoctorReviewRepository.RatingSummary summary) {
        if (summary == null || summary.getReviewCount() == 0 || summary.getAverage() == null) {
            return Rating.NONE;
        }
        BigDecimal average = BigDecimal.valueOf(summary.getAverage()).setScale(2, RoundingMode.HALF_UP);
        return new Rating(average, summary.getReviewCount());
    }

    /**
     * Earliest bookable window of each doctor, computed by the database in one query: open, in the
     * future and without an active appointment (PENDING, CONFIRMED or an unexpired PENDING_PAYMENT
     * hold). A doctor with no such window is absent from the map, which the response reports as
     * {@code firstAvailableSlot = null}.
     */
    private Map<Long, Instant> firstAvailableFor(List<Doctor> doctors) {
        if (doctors.isEmpty()) {
            return Map.of();
        }
        List<Long> doctorIds = doctors.stream().map(Doctor::getId).distinct().toList();
        Map<Long, Instant> firstAvailable = new HashMap<>();
        for (AvailabilitySlotRepository.FirstAvailableSlot row
                : slotRepository.findFirstAvailableSlots(doctorIds, clock.instant(), ACTIVE_STATUSES)) {
            firstAvailable.put(row.getDoctorId(), row.getFirstStart());
        }
        return firstAvailable;
    }

    private DoctorProfileResponse toProfile(Doctor doctor, BigDecimal distanceKm, Rating rating,
                                            Instant firstAvailableSlot) {
        return doctorMapper.toProfile(doctor, rating.average(), rating.count(), distanceKm,
                firstAvailableSlot);
    }

    private static BigDecimal floorDegrees(double value) {
        return BigDecimal.valueOf(value).setScale(6, RoundingMode.FLOOR);
    }

    private static BigDecimal ceilDegrees(double value) {
        return BigDecimal.valueOf(value).setScale(6, RoundingMode.CEILING);
    }

    private static double wrapLongitude(double longitude) {
        if (longitude > 180) {
            return longitude - 360;
        }
        if (longitude < -180) {
            return longitude + 360;
        }
        return longitude;
    }

    /** Great-circle distance in kilometres, rounded to one decimal for the response. */
    private static BigDecimal distanceKm(double fromLat, double fromLng, Doctor doctor) {
        double toLat = doctor.getLatitude().doubleValue();
        double toLng = doctor.getLongitude().doubleValue();
        double deltaLat = Math.toRadians(toLat - fromLat);
        double deltaLng = Math.toRadians(toLng - fromLng);
        double a = Math.pow(Math.sin(deltaLat / 2), 2)
                + Math.cos(Math.toRadians(fromLat)) * Math.cos(Math.toRadians(toLat))
                * Math.pow(Math.sin(deltaLng / 2), 2);
        double distance = EARTH_RADIUS_KM * 2 * Math.asin(Math.sqrt(a));
        return BigDecimal.valueOf(distance).setScale(1, RoundingMode.HALF_UP);
    }

    /** Rating pair; {@link #NONE} keeps "no approved review yet" distinct from a zero rating. */
    private record Rating(BigDecimal average, Long count) {
        static final Rating NONE = new Rating(null, null);
    }
}
