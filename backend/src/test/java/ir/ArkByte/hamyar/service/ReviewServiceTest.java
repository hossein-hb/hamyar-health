package ir.ArkByte.hamyar.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.when;

import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import ir.ArkByte.hamyar.appointment.api.dto.CreateReviewRequest;
import ir.ArkByte.hamyar.appointment.api.dto.ReviewResponse;
import ir.ArkByte.hamyar.appointment.domain.Appointment;
import ir.ArkByte.hamyar.appointment.domain.AppointmentStatus;
import ir.ArkByte.hamyar.appointment.domain.DoctorReview;
import ir.ArkByte.hamyar.appointment.domain.ReviewModerationStatus;
import ir.ArkByte.hamyar.appointment.mapper.AppointmentMapper;
import ir.ArkByte.hamyar.appointment.repository.AppointmentRepository;
import ir.ArkByte.hamyar.appointment.repository.DoctorReviewRepository;
import ir.ArkByte.hamyar.appointment.service.ReviewService;
import ir.ArkByte.hamyar.audit.service.AuditService;
import ir.ArkByte.hamyar.common.exception.BusinessRuleViolationException;
import ir.ArkByte.hamyar.common.exception.ConflictException;
import ir.ArkByte.hamyar.common.exception.ResourceNotFoundException;
import ir.ArkByte.hamyar.doctor.domain.Doctor;
import ir.ArkByte.hamyar.doctor.domain.Specialty;
import ir.ArkByte.hamyar.doctor.mapper.DoctorMapper;
import ir.ArkByte.hamyar.doctor.repository.DoctorRepository;
import ir.ArkByte.hamyar.support.TestFixtures;
import ir.ArkByte.hamyar.user.domain.RoleName;
import ir.ArkByte.hamyar.user.domain.User;
import ir.ArkByte.hamyar.user.repository.UserRepository;

/** Review rules of ERD D18: completed visit, one review, unapproved by default. */
@ExtendWith(MockitoExtension.class)
class ReviewServiceTest {

    @Mock private DoctorReviewRepository reviewRepository;
    @Mock private AppointmentRepository appointmentRepository;
    @Mock private DoctorRepository doctorRepository;
    @Mock private UserRepository userRepository;
    @Mock private AuditService auditService;

    private ReviewService reviewService;
    private User patient;
    private Doctor doctor;
    private Appointment appointment;

    @BeforeEach
    void setUp() {
        reviewService = new ReviewService(reviewRepository, appointmentRepository, doctorRepository,
                userRepository, new AppointmentMapper(new DoctorMapper()), auditService);

        patient = TestFixtures.user(10L, RoleName.PATIENT);
        User doctorUser = TestFixtures.user(20L, RoleName.DOCTOR);
        Specialty specialty = TestFixtures.specialty(3, "Cardiology");
        doctor = TestFixtures.doctor(20L, doctorUser, specialty);
        appointment = TestFixtures.appointment(501L, patient, doctor,
                TestFixtures.slot(5L, doctor), null);
        lenient().when(reviewRepository.save(any(DoctorReview.class)))
                .thenAnswer(call -> call.getArgument(0));
    }

    @Test
    @DisplayName("a review of a completed visit is stored unapproved")
    void completedVisitCanBeReviewed() {
        appointment.setStatus(AppointmentStatus.COMPLETED);
        when(appointmentRepository.findByIdAndPatientId(501L, 10L)).thenReturn(Optional.of(appointment));
        when(reviewRepository.existsByAppointmentId(501L)).thenReturn(false);
        when(userRepository.findById(10L)).thenReturn(Optional.of(patient));

        ReviewResponse response = reviewService.create(10L, 501L,
                new CreateReviewRequest(5, "خیلی خوب بود"));

        assertEquals(Short.valueOf((short) 5), response.rating());
        assertEquals(ReviewModerationStatus.PENDING, response.moderationStatus());
    }

    @Test
    @DisplayName("an appointment that is not completed cannot be reviewed")
    void unfinishedVisitCannotBeReviewed() {
        appointment.setStatus(AppointmentStatus.CONFIRMED);
        when(appointmentRepository.findByIdAndPatientId(501L, 10L)).thenReturn(Optional.of(appointment));

        assertThrows(BusinessRuleViolationException.class,
                () -> reviewService.create(10L, 501L, new CreateReviewRequest(5, null)));
    }

    @Test
    @DisplayName("one review per appointment")
    void duplicateReviewIsRejected() {
        appointment.setStatus(AppointmentStatus.COMPLETED);
        when(appointmentRepository.findByIdAndPatientId(501L, 10L)).thenReturn(Optional.of(appointment));
        when(reviewRepository.existsByAppointmentId(501L)).thenReturn(true);

        assertThrows(ConflictException.class,
                () -> reviewService.create(10L, 501L, new CreateReviewRequest(4, null)));
    }

    @Test
    @DisplayName("a review of another patient is invisible")
    void foreignReviewIsNotFound() {
        when(reviewRepository.findByIdAndPatientId(9L, 10L)).thenReturn(Optional.empty());

        assertThrows(ResourceNotFoundException.class, () -> reviewService.delete(10L, 9L));
    }
}
