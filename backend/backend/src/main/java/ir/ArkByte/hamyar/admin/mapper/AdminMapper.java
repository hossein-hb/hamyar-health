package ir.ArkByte.hamyar.admin.mapper;

import org.springframework.stereotype.Component;

import ir.ArkByte.hamyar.admin.api.dto.AdminDoctorSummaryResponse;
import ir.ArkByte.hamyar.admin.api.dto.AdminReviewSummaryResponse;
import ir.ArkByte.hamyar.appointment.domain.DoctorReview;
import ir.ArkByte.hamyar.doctor.domain.Doctor;
import ir.ArkByte.hamyar.doctor.mapper.DoctorMapper;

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

    /** Review row of the moderation queue; no patient identity beyond the id. */
    public AdminReviewSummaryResponse toReviewSummary(DoctorReview review) {
        return new AdminReviewSummaryResponse(
                review.getId(),
                review.getAppointment().getId(),
                review.getDoctor().getId(),
                review.getPatient().getId(),
                review.getRating() == null ? null : review.getRating().intValue(),
                review.getComment(),
                review.isApproved(),
                review.getCreatedAt());
    }
}
