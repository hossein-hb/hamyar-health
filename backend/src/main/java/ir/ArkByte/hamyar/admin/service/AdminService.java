package ir.ArkByte.hamyar.admin.service;

import java.io.IOException;
import java.io.InputStream;
import java.time.Clock;
import java.util.List;

import org.springframework.core.io.ClassPathResource;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;

import ir.ArkByte.hamyar.admin.api.dto.AdminDoctorSummaryResponse;
import ir.ArkByte.hamyar.admin.api.dto.AdminRejectDoctorRequest;
import ir.ArkByte.hamyar.admin.api.dto.AdminReviewSummaryResponse;
import ir.ArkByte.hamyar.admin.api.dto.AdminSpecialtyRequest;
import ir.ArkByte.hamyar.admin.api.dto.AdminUpdateUserStatusRequest;
import ir.ArkByte.hamyar.admin.api.dto.AdminUserSummaryResponse;
import ir.ArkByte.hamyar.admin.api.dto.AssessmentScenarioResponse;
import ir.ArkByte.hamyar.admin.mapper.AdminMapper;
import ir.ArkByte.hamyar.appointment.domain.DoctorReview;
import ir.ArkByte.hamyar.appointment.domain.ReviewModerationStatus;
import ir.ArkByte.hamyar.appointment.repository.DoctorReviewRepository;
import ir.ArkByte.hamyar.appointment.repository.DoctorReviewSpecifications;
import ir.ArkByte.hamyar.audit.service.AuditService;
import ir.ArkByte.hamyar.auth.service.AccessTokenStore;
import ir.ArkByte.hamyar.common.exception.BusinessRuleViolationException;
import ir.ArkByte.hamyar.common.security.ActiveUserDirectory;
import ir.ArkByte.hamyar.common.exception.ConflictException;
import ir.ArkByte.hamyar.common.exception.ResourceNotFoundException;
import ir.ArkByte.hamyar.common.mapper.PageMapper;
import ir.ArkByte.hamyar.common.web.PageResponse;
import ir.ArkByte.hamyar.doctor.api.dto.SpecialtyResponse;
import ir.ArkByte.hamyar.doctor.domain.Doctor;
import ir.ArkByte.hamyar.doctor.domain.DoctorVerificationStatus;
import ir.ArkByte.hamyar.doctor.domain.Specialty;
import ir.ArkByte.hamyar.doctor.mapper.DoctorMapper;
import ir.ArkByte.hamyar.doctor.repository.DoctorRepository;
import ir.ArkByte.hamyar.doctor.repository.SpecialtyRepository;
import ir.ArkByte.hamyar.notification.domain.NotificationEntityType;
import ir.ArkByte.hamyar.notification.domain.NotificationType;
import ir.ArkByte.hamyar.notification.service.NotificationService;
import ir.ArkByte.hamyar.user.api.dto.UserSummaryResponse;
import ir.ArkByte.hamyar.user.domain.RoleName;
import ir.ArkByte.hamyar.user.domain.User;
import ir.ArkByte.hamyar.user.repository.UserSpecifications;
import ir.ArkByte.hamyar.user.mapper.UserMapper;
import ir.ArkByte.hamyar.user.repository.RefreshTokenRepository;
import ir.ArkByte.hamyar.user.repository.UserRepository;

/**
 * Admin verification, reference data and moderation (Sprint 3: 3.7.1-3.7.8; Sprint 4: 4.2.1).
 *
 * <p>Verification is the only gate between a pending doctor and public visibility (ERD D31); every
 * state change notifies the affected user and records the acting admin for the audit triggers.</p>
 */
@Service
@Transactional(readOnly = true)
public class AdminService {

    private static final String SCENARIOS_RESOURCE = "assessment-scenarios.json";

    private final DoctorRepository doctorRepository;
    private final UserRepository userRepository;
    private final SpecialtyRepository specialtyRepository;
    private final DoctorReviewRepository reviewRepository;
    private final AdminMapper adminMapper;
    private final DoctorMapper doctorMapper;
    private final UserMapper userMapper;
    private final NotificationService notificationService;
    private final AuditService auditService;
    private final ObjectMapper objectMapper;
    private final Clock clock;
    private final ActiveUserDirectory activeUserDirectory;
    private final RefreshTokenRepository refreshTokenRepository;
    private final AccessTokenStore accessTokenStore;

    public AdminService(DoctorRepository doctorRepository, UserRepository userRepository,
                        SpecialtyRepository specialtyRepository,
                        DoctorReviewRepository reviewRepository, AdminMapper adminMapper,
                        DoctorMapper doctorMapper, UserMapper userMapper,
                        NotificationService notificationService, AuditService auditService,
                        ObjectMapper objectMapper, Clock clock,
                        ActiveUserDirectory activeUserDirectory,
                        RefreshTokenRepository refreshTokenRepository,
                        AccessTokenStore accessTokenStore) {
        this.doctorRepository = doctorRepository;
        this.userRepository = userRepository;
        this.specialtyRepository = specialtyRepository;
        this.reviewRepository = reviewRepository;
        this.adminMapper = adminMapper;
        this.doctorMapper = doctorMapper;
        this.userMapper = userMapper;
        this.notificationService = notificationService;
        this.auditService = auditService;
        this.objectMapper = objectMapper;
        this.clock = clock;
        this.activeUserDirectory = activeUserDirectory;
        this.refreshTokenRepository = refreshTokenRepository;
        this.accessTokenStore = accessTokenStore;
    }

    /** Sprint 3: GET /admin/doctors - verification queue by status. */
    public PageResponse<AdminDoctorSummaryResponse> doctors(DoctorVerificationStatus status,
                                                            Pageable pageable) {
        Page<Doctor> page = status == null
                ? doctorRepository.findAll(pageable)
                : doctorRepository.findByVerificationStatus(status, pageable);
        return PageMapper.toPageResponse(page, adminMapper::toDoctorSummary);
    }

    /** Sprint 3: PATCH /admin/doctors/{id}/verify - approve from PENDING or REJECTED. */
    @Transactional
    public AdminDoctorSummaryResponse verify(Long adminId, Long doctorId) {
        Doctor doctor = requireDoctor(doctorId);
        if (doctor.getVerificationStatus() == DoctorVerificationStatus.VERIFIED) {
            throw ConflictException.invalidState("این پزشک قبلاً تایید شده است");
        }
        auditService.recordActor(adminId);
        doctor.setVerificationStatus(DoctorVerificationStatus.VERIFIED);
        doctor.setVerifiedAt(clock.instant());
        doctor.setRejectionReason(null);
        Doctor saved = doctorRepository.save(doctor);

        notificationService.notify(saved.getUser(), NotificationType.DOCTOR_VERIFIED,
                "حساب پزشکی تایید شد", "پروفایل شما تایید شد و در جست‌وجو نمایش داده می‌شود.",
                NotificationEntityType.DOCTOR, saved.getId());
        return adminMapper.toDoctorSummary(saved);
    }

    /** Sprint 3: PATCH /admin/doctors/{id}/reject - records the rejection reason. */
    @Transactional
    public AdminDoctorSummaryResponse reject(Long adminId, Long doctorId,
                                             AdminRejectDoctorRequest request) {
        Doctor doctor = requireDoctor(doctorId);
        if (doctor.getVerificationStatus() == DoctorVerificationStatus.VERIFIED) {
            throw ConflictException.invalidState("حساب تاییدشده را نمی‌توان رد کرد");
        }
        auditService.recordActor(adminId);
        doctor.setVerificationStatus(DoctorVerificationStatus.REJECTED);
        doctor.setRejectionReason(request.reason());
        Doctor saved = doctorRepository.save(doctor);

        notificationService.notify(saved.getUser(), NotificationType.DOCTOR_REJECTED,
                "حساب پزشکی رد شد", "دلیل رد: " + request.reason(),
                NotificationEntityType.DOCTOR, saved.getId());
        return adminMapper.toDoctorSummary(saved);
    }

    /** GET /admin/users - account search by role, active flag and text. */
    public PageResponse<AdminUserSummaryResponse> users(RoleName role, Boolean isActive, String q,
                                                        Pageable pageable) {
        Page<User> page = userRepository.findAll(
                UserSpecifications.adminSearch(role, isActive, q), pageable);
        return PageMapper.toPageResponse(page, this::toAdminUserSummary);
    }

    private AdminUserSummaryResponse toAdminUserSummary(User user) {
        return new AdminUserSummaryResponse(
                user.getId(),
                user.getRole().getName(),
                user.getFullName(),
                user.getEmail(),
                user.getPhone(),
                user.isActive(),
                user.getCreatedAt(),
                user.getLastLoginAt());
    }

    /** Sprint 3: PATCH /admin/users/{id}/status - enable or disable an account. */
    @Transactional
    public UserSummaryResponse updateUserStatus(Long adminId, Long userId,
                                                AdminUpdateUserStatusRequest request) {
        if (adminId != null && adminId.equals(userId)) {
            throw new BusinessRuleViolationException("نمی‌توانید وضعیت حساب خود را تغییر دهید");
        }
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("کاربر یافت نشد"));
        auditService.recordActor(adminId);
        boolean active = Boolean.TRUE.equals(request.isActive());
        user.setActive(active);
        User saved = userRepository.save(user);
        // A deactivated account must stop working immediately, not after the ActiveUserDirectory
        // cache (30s) expires; a re-enabled one is dropped too so the next request re-reads it.
        activeUserDirectory.invalidate(userId);
        if (!active) {
            refreshTokenRepository.revokeAllActiveByUserId(userId, clock.instant());
            accessTokenStore.revokeAllForUser(userId);
        }
        return userMapper.toSummary(saved);
    }

    /** Sprint 3: POST /admin/specialties - add reference data. */
    @Transactional
    public SpecialtyResponse createSpecialty(Long adminId, AdminSpecialtyRequest request) {
        String name = request.name().trim();
        if (specialtyRepository.existsByNameIgnoreCase(name)) {
            throw ConflictException.duplicate("این تخصص قبلاً ثبت شده است");
        }
        auditService.recordActor(adminId);
        Specialty specialty = specialtyRepository.save(new Specialty(name));
        return doctorMapper.toSpecialty(specialty);
    }

    /** Sprint 3: PUT /admin/specialties/{id} - rename reference data. */
    @Transactional
    public SpecialtyResponse updateSpecialty(Long adminId, Integer specialtyId,
                                             AdminSpecialtyRequest request) {
        Specialty specialty = specialtyRepository.findById(specialtyId)
                .orElseThrow(() -> new ResourceNotFoundException("تخصص یافت نشد"));
        String name = request.name().trim();
        if (!specialty.getName().equalsIgnoreCase(name)
                && specialtyRepository.existsByNameIgnoreCase(name)) {
            throw ConflictException.duplicate("این تخصص قبلاً ثبت شده است");
        }
        auditService.recordActor(adminId);
        specialty.setName(name);
        return doctorMapper.toSpecialty(specialtyRepository.save(specialty));
    }

    /** Sprint 3: GET /admin/reviews - moderation queue, optionally filtered by status. */
    public PageResponse<AdminReviewSummaryResponse> reviews(ReviewModerationStatus status,
                                                            Boolean isApproved,
                                                            Pageable pageable) {
        ReviewModerationStatus filter = status;
        if (filter == null && isApproved != null) {
            filter = isApproved ? ReviewModerationStatus.APPROVED
                    : ReviewModerationStatus.PENDING;
        }
        Page<DoctorReview> page = reviewRepository.findAll(
                DoctorReviewSpecifications.withStatus(filter), pageable);
        return PageMapper.toPageResponse(page, adminMapper::toReviewSummary);
    }

    /** All details of one review, whatever its moderation status. */
    public AdminReviewSummaryResponse review(Long reviewId) {
        DoctorReview review = reviewRepository.findDetailedById(reviewId)
                .orElseThrow(() -> new ResourceNotFoundException("نظر یافت نشد"));
        return adminMapper.toReviewSummary(review);
    }

    /** PATCH /admin/reviews/{id}/approve - approving publishes the review. */
    @Transactional
    public AdminReviewSummaryResponse approveReview(Long adminId, Long reviewId) {
        return moderateReview(adminId, reviewId, ReviewModerationStatus.APPROVED);
    }

    /** PATCH /admin/reviews/{id}/reject - rejects a pending review; it stays private. */
    @Transactional
    public AdminReviewSummaryResponse rejectReview(Long adminId, Long reviewId) {
        return moderateReview(adminId, reviewId, ReviewModerationStatus.REJECTED);
    }

    private AdminReviewSummaryResponse moderateReview(Long adminId, Long reviewId,
                                                      ReviewModerationStatus target) {
        DoctorReview review = reviewRepository.findById(reviewId)
                .orElseThrow(() -> new ResourceNotFoundException("نظر یافت نشد"));
        if (review.getModerationStatus() != ReviewModerationStatus.PENDING) {
            throw ConflictException.invalidState("این نظر قبلاً بررسی شده است");
        }
        User admin = userRepository.findById(adminId)
                .orElseThrow(() -> new ResourceNotFoundException("کاربر یافت نشد"));
        auditService.recordActor(adminId);
        review.setModerationStatus(target);
        review.setApprovedBy(admin);
        review.setModeratedAt(clock.instant());
        return adminMapper.toReviewSummary(reviewRepository.save(review));
    }

    /**
     * Sprint 4: GET /admin/assessment-scenarios - the static KPI-6 test set from the classpath
     * ({@code assessment-scenarios.json}); no table and no state (API 4.2.1).
     */
    public List<AssessmentScenarioResponse> assessmentScenarios() {
        ClassPathResource resource = new ClassPathResource(SCENARIOS_RESOURCE);
        try (InputStream input = resource.getInputStream()) {
            return objectMapper.readValue(input, new TypeReference<List<AssessmentScenarioResponse>>() {
            });
        } catch (IOException exception) {
            throw new IllegalStateException("cannot read " + SCENARIOS_RESOURCE, exception);
        }
    }

    private Doctor requireDoctor(Long doctorId) {
        return doctorRepository.findById(doctorId)
                .orElseThrow(() -> new ResourceNotFoundException("پزشک یافت نشد"));
    }
}
