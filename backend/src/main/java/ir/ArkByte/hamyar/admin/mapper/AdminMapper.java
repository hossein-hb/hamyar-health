package ir.ArkByte.hamyar.admin.mapper;

import org.springframework.stereotype.Component;

import ir.ArkByte.hamyar.admin.api.dto.AdminDoctorSummaryResponse;
import ir.ArkByte.hamyar.admin.api.dto.AdminReviewSummaryResponse;
import ir.ArkByte.hamyar.appointment.domain.DoctorReview;
import ir.ArkByte.hamyar.doctor.domain.Doctor;
import ir.ArkByte.hamyar.doctor.mapper.DoctorMapper;
import ir.ArkByte.hamyar.user.domain.User;

/**
 * Stateless mappings of the admin verification and moderation queues.
 *
 * <p>Requires fetched: {@code doctor.user}, {@code doctor.specialty}, and for a review
 * {@code review.appointment}, {@code review.doctor} and {@code review.patient} (ids only).
 */
@Component
public class AdminMapper {

    private final DoctorMapper doctorMapper;

    public AdminMapper(DoctorMapper doctorMapper) {
        this.doctorMapper = doctorMapper;
    }

    /** Doctor row of the verification queue, including the license and profile data. */
    public AdminDoctorSummaryResponse toDoctorSummary(Doctor doctor) {
        return new AdminDoctorSummaryResponse(
                doctor.getId(),
                doctor.getUser().getFullName(),
                doctor.getUser().getEmail(),
                doctor.getLicenseNumber(),
                doctor.getVerificationStatus(),
                doctorMapper.toSpecialty(doctor.getSpecialty()),
                doctor.getBio(),
                doctor.getClinicAddress(),
                doctor.getVerifiedAt(),
                doctor.getRejectionReason(),
                doctor.getCreatedAt());
    }

    /** Review row of the moderation queue with doctor, author and moderator details. */
    public AdminReviewSummaryResponse toReviewSummary(DoctorReview review) {
        User moderator = review.getApprovedBy();
        return new AdminReviewSummaryResponse(
                review.getId(),
                review.getAppointment().getId(),
                review.getDoctor().getId(),
                review.getDoctor().getUser().getFullName(),
                review.getPatient().getId(),
                review.getPatient().getFullName(),
                review.getRating() == null ? null : review.getRating().intValue(),
                review.getComment(),
                review.getModerationStatus(),
                review.getCreatedAt(),
                review.getModeratedAt(),
                moderator == null ? null : moderator.getId(),
                moderator == null ? null : moderator.getFullName());
    }
}
