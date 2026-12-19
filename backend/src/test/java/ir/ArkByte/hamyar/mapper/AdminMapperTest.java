package ir.ArkByte.hamyar.mapper;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

import org.junit.jupiter.api.Test;

import ir.ArkByte.hamyar.admin.api.dto.AdminDoctorSummaryResponse;
import ir.ArkByte.hamyar.admin.api.dto.AdminReviewSummaryResponse;
import ir.ArkByte.hamyar.admin.mapper.AdminMapper;
import ir.ArkByte.hamyar.appointment.domain.Appointment;
import ir.ArkByte.hamyar.appointment.domain.DoctorReview;
import ir.ArkByte.hamyar.appointment.domain.ReviewModerationStatus;
import ir.ArkByte.hamyar.doctor.domain.AvailabilitySlot;
import ir.ArkByte.hamyar.doctor.domain.Doctor;
import ir.ArkByte.hamyar.doctor.domain.DoctorVerificationStatus;
import ir.ArkByte.hamyar.doctor.domain.Specialty;
import ir.ArkByte.hamyar.doctor.mapper.DoctorMapper;
import ir.ArkByte.hamyar.support.TestFixtures;
import ir.ArkByte.hamyar.user.domain.RoleName;
import ir.ArkByte.hamyar.user.domain.User;

class AdminMapperTest {

    private final AdminMapper mapper = new AdminMapper(new DoctorMapper());

    private final User doctorUser = TestFixtures.user(12L, RoleName.DOCTOR);
    private final Specialty specialty = TestFixtures.specialty(4, "قلب و عروق");
    private final Doctor doctor = TestFixtures.doctor(12L, doctorUser, specialty);

    @Test
    void doctorSummaryIsFullyPopulated() {
        AdminDoctorSummaryResponse response = mapper.toDoctorSummary(doctor);

        assertEquals(12L, response.id());
        assertEquals("کاربر 12", response.name());
        assertEquals("user12@example.com", response.email());
        assertEquals("LIC-12345", response.licenseNumber());
        assertNotNull(response.verificationStatus());
        assertNotNull(response.specialty());
        assertNotNull(response.createdAt());
        TestFixtures.assertNoForbiddenComponents(response);
    }

    @Test
    void reviewSummaryCarriesDoctorAuthorAndModerationDetails() {
        User patient = TestFixtures.user(42L, RoleName.PATIENT);
        AvailabilitySlot slot = TestFixtures.slot(345L, doctor);
        Appointment appointment = TestFixtures.appointment(501L, patient, doctor, slot, null);
        DoctorReview review = TestFixtures.review(7L, doctor, patient, appointment);

        AdminReviewSummaryResponse response = mapper.toReviewSummary(review);

        assertEquals(7L, response.id());
        assertEquals(501L, response.appointmentId());
        assertEquals(12L, response.doctorId());
        assertEquals("کاربر 12", response.doctorName());
        assertEquals(42L, response.patientId());
        assertEquals("کاربر 42", response.patientName());
        assertEquals(5, response.rating());
        assertEquals(ReviewModerationStatus.PENDING, response.moderationStatus());
        assertNotNull(response.comment());
        assertNull(response.moderatedAt());
        assertNull(response.moderatorId());
        assertNull(response.moderatorName());
        TestFixtures.assertNoForbiddenComponents(response);
    }

    @Test
    void approvedReviewCarriesModeratorAndTimestamp() {
        User patient = TestFixtures.user(42L, RoleName.PATIENT);
        User admin = TestFixtures.user(1L, RoleName.ADMIN);
        AvailabilitySlot slot = TestFixtures.slot(345L, doctor);
        Appointment appointment = TestFixtures.appointment(501L, patient, doctor, slot, null);
        DoctorReview review = TestFixtures.review(7L, doctor, patient, appointment);
        review.setModerationStatus(ReviewModerationStatus.APPROVED);
        review.setApprovedBy(admin);
        review.setModeratedAt(TestFixtures.NOW);

        AdminReviewSummaryResponse response = mapper.toReviewSummary(review);

        assertEquals(ReviewModerationStatus.APPROVED, response.moderationStatus());
        assertEquals(TestFixtures.NOW, response.moderatedAt());
        assertEquals(1L, response.moderatorId());
        assertEquals("کاربر 1", response.moderatorName());
    }

    @Test
    void nullableRatingDoesNotThrow() {
        User patient = TestFixtures.user(42L, RoleName.PATIENT);
        AvailabilitySlot slot = TestFixtures.slot(345L, doctor);
        Appointment appointment = TestFixtures.appointment(501L, patient, doctor, slot, null);
        DoctorReview review = TestFixtures.review(7L, doctor, patient, appointment);
        TestFixtures.setField(review, "rating", null);

        assertNull(mapper.toReviewSummary(review).rating());
    }

    @Test
    void rejectedDoctorKeepsTheReason() {
        doctor.setVerificationStatus(DoctorVerificationStatus.REJECTED);
        doctor.setRejectionReason("مدرک ناخواناست");

        AdminDoctorSummaryResponse response = mapper.toDoctorSummary(doctor);

        assertEquals(DoctorVerificationStatus.REJECTED, response.verificationStatus());
        assertEquals("مدرک ناخواناست", response.rejectionReason());
    }

    @Test
    void mapperHoldsNoPersistenceInfrastructure() {
        TestFixtures.assertNoPersistenceFields(AdminMapper.class);
    }
}
