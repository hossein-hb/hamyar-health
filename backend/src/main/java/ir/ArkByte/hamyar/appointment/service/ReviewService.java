package ir.ArkByte.hamyar.appointment.service;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import ir.ArkByte.hamyar.appointment.api.dto.CreateReviewRequest;
import ir.ArkByte.hamyar.appointment.api.dto.ReviewResponse;
import ir.ArkByte.hamyar.appointment.domain.Appointment;
import ir.ArkByte.hamyar.appointment.domain.AppointmentStatus;
import ir.ArkByte.hamyar.appointment.domain.DoctorReview;
import ir.ArkByte.hamyar.appointment.mapper.AppointmentMapper;
import ir.ArkByte.hamyar.appointment.repository.AppointmentRepository;
import ir.ArkByte.hamyar.appointment.repository.DoctorReviewRepository;
import ir.ArkByte.hamyar.audit.service.AuditService;
import ir.ArkByte.hamyar.common.exception.BusinessRuleViolationException;
import ir.ArkByte.hamyar.common.exception.ConflictException;
import ir.ArkByte.hamyar.common.exception.ResourceNotFoundException;
import ir.ArkByte.hamyar.common.mapper.PageMapper;
import ir.ArkByte.hamyar.common.web.PageResponse;
import ir.ArkByte.hamyar.doctor.domain.DoctorVerificationStatus;
import ir.ArkByte.hamyar.doctor.repository.DoctorRepository;
import ir.ArkByte.hamyar.user.domain.User;
import ir.ArkByte.hamyar.user.repository.UserRepository;

/**
 * Moderated doctor reviews (Sprint 4: 4.3.2-4.3.4; ERD D18).
 *
 * <p>A review is only possible for the patient of a {@code COMPLETED} appointment and only once;
 * it starts unapproved, so the public list and the rating never include unmoderated content.</p>
 */
@Service
@Transactional(readOnly = true)
public class ReviewService {

    private final DoctorReviewRepository reviewRepository;
    private final AppointmentRepository appointmentRepository;
    private final DoctorRepository doctorRepository;
    private final UserRepository userRepository;
    private final AppointmentMapper appointmentMapper;
    private final AuditService auditService;

    public ReviewService(DoctorReviewRepository reviewRepository,
                         AppointmentRepository appointmentRepository,
                         DoctorRepository doctorRepository,
                         UserRepository userRepository,
                         AppointmentMapper appointmentMapper,
                         AuditService auditService) {
        this.reviewRepository = reviewRepository;
        this.appointmentRepository = appointmentRepository;
        this.doctorRepository = doctorRepository;
        this.userRepository = userRepository;
        this.appointmentMapper = appointmentMapper;
        this.auditService = auditService;
    }

    /** Sprint 4: POST /appointments/{id}/review - one unapproved review per completed visit. */
    @Transactional
    public ReviewResponse create(Long userId, Long appointmentId, CreateReviewRequest request) {
        Appointment appointment = appointmentRepository.findByIdAndPatientId(appointmentId, userId)
                .orElseThrow(() -> new ResourceNotFoundException("نوبت یافت نشد"));
        if (appointment.getStatus() != AppointmentStatus.COMPLETED) {
            throw new BusinessRuleViolationException(
                    "ثبت نظر فقط برای نوبت تکمیل‌شده امکان‌پذیر است");
        }
        if (reviewRepository.existsByAppointmentId(appointmentId)) {
            throw ConflictException.duplicate("برای این نوبت قبلاً نظر ثبت شده است");
        }
        User patient = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("کاربر یافت نشد"));
        DoctorReview review = appointmentMapper.toNewReview(request, appointment.getDoctor(), patient,
                appointment);
        review.setModerationStatus(ir.ArkByte.hamyar.appointment.domain.ReviewModerationStatus.PENDING);
        auditService.recordActor(userId);
        return appointmentMapper.toReviewResponse(reviewRepository.save(review));
    }

    /** Sprint 4: GET /doctors/{id}/reviews - approved reviews of a VERIFIED doctor. */
    public PageResponse<ReviewResponse> listForDoctor(Long doctorId, Pageable pageable) {
        doctorRepository.findByIdAndVerificationStatus(doctorId, DoctorVerificationStatus.VERIFIED)
                .orElseThrow(() -> new ResourceNotFoundException("پزشک یافت نشد"));
        Page<DoctorReview> page = reviewRepository.findApprovedByDoctor(doctorId, pageable);
        return PageMapper.toPageResponse(page, appointmentMapper::toReviewResponse);
    }

    /** Sprint 4: DELETE /reviews/{id} - the author removes their own review. */
    @Transactional
    public void delete(Long userId, Long reviewId) {
        DoctorReview review = reviewRepository.findByIdAndPatientId(reviewId, userId)
                .orElseThrow(() -> new ResourceNotFoundException("نظر یافت نشد"));
        reviewRepository.delete(review);
    }
}
