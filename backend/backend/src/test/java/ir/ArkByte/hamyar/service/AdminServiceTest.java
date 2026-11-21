package ir.ArkByte.hamyar.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.ZoneOffset;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import ir.ArkByte.hamyar.admin.api.dto.AdminDoctorSummaryResponse;
import ir.ArkByte.hamyar.admin.api.dto.AdminRejectDoctorRequest;
import ir.ArkByte.hamyar.admin.api.dto.AdminReviewSummaryResponse;
import ir.ArkByte.hamyar.admin.mapper.AdminMapper;
import ir.ArkByte.hamyar.admin.service.AdminService;
import ir.ArkByte.hamyar.appointment.domain.DoctorReview;
import ir.ArkByte.hamyar.appointment.repository.DoctorReviewRepository;
import ir.ArkByte.hamyar.audit.service.AuditService;
import ir.ArkByte.hamyar.common.exception.ConflictException;
import ir.ArkByte.hamyar.doctor.domain.Doctor;
import ir.ArkByte.hamyar.doctor.domain.DoctorVerificationStatus;
import ir.ArkByte.hamyar.doctor.domain.Specialty;
import ir.ArkByte.hamyar.doctor.mapper.DoctorMapper;
import ir.ArkByte.hamyar.doctor.repository.DoctorRepository;
import ir.ArkByte.hamyar.doctor.repository.SpecialtyRepository;
import ir.ArkByte.hamyar.notification.domain.NotificationType;
import ir.ArkByte.hamyar.notification.service.NotificationService;
import ir.ArkByte.hamyar.support.TestFixtures;
import ir.ArkByte.hamyar.user.domain.RoleName;
import ir.ArkByte.hamyar.user.domain.User;
import ir.ArkByte.hamyar.user.mapper.UserMapper;
import ir.ArkByte.hamyar.user.repository.UserRepository;
import tools.jackson.databind.json.JsonMapper;

/** Doctor verification and moderation rules of {@link AdminService} (ERD D31, D18). */
@ExtendWith(MockitoExtension.class)
class AdminServiceTest {

    @Mock private DoctorRepository doctorRepository;
    @Mock private UserRepository userRepository;
    @Mock private SpecialtyRepository specialtyRepository;
    @Mock private DoctorReviewRepository reviewRepository;
    @Mock private NotificationService notificationService;
    @Mock private AuditService auditService;

    private AdminService adminService;
    private Doctor doctor;

    @BeforeEach
    void setUp() {
        adminService = new AdminService(doctorRepository, userRepository, specialtyRepository,
                reviewRepository, new AdminMapper(new DoctorMapper()), new DoctorMapper(),
                new UserMapper(), notificationService, auditService,
                JsonMapper.builder().build(), Clock.fixed(TestFixtures.NOW, ZoneOffset.UTC));

        User doctorUser = TestFixtures.user(20L, RoleName.DOCTOR);
        Specialty specialty = TestFixtures.specialty(3, "Cardiology");
        doctor = TestFixtures.doctor(20L, doctorUser, specialty);
        doctor.setVerificationStatus(DoctorVerificationStatus.PENDING);
        lenient().when(doctorRepository.save(any(Doctor.class)))
                .thenAnswer(call -> call.getArgument(0));
    }

    @Test
    @DisplayName("a pending doctor becomes VERIFIED with a timestamp")
    void pendingDoctorIsVerified() {
        when(doctorRepository.findById(20L)).thenReturn(Optional.of(doctor));

        AdminDoctorSummaryResponse response = adminService.verify(1L, 20L);

        assertEquals(DoctorVerificationStatus.VERIFIED, response.verificationStatus());
        assertEquals(TestFixtures.NOW, doctor.getVerifiedAt());
        assertNull(doctor.getRejectionReason());
        verify(notificationService).notify(any(User.class), any(NotificationType.class),
                any(String.class), any(String.class), any(), any());
    }

    @Test
    @DisplayName("an already verified doctor cannot be verified again")
    void verifiedDoctorCannotBeVerifiedAgain() {
        doctor.setVerificationStatus(DoctorVerificationStatus.VERIFIED);
        when(doctorRepository.findById(20L)).thenReturn(Optional.of(doctor));

        assertThrows(ConflictException.class, () -> adminService.verify(1L, 20L));
    }

    @Test
    @DisplayName("rejection records the reason and notifies the doctor")
    void rejectionRecordsReason() {
        when(doctorRepository.findById(20L)).thenReturn(Optional.of(doctor));

        AdminDoctorSummaryResponse response = adminService.reject(1L, 20L,
                new AdminRejectDoctorRequest("مدرک ناقص است"));

        assertEquals(DoctorVerificationStatus.REJECTED, response.verificationStatus());
        assertEquals("مدرک ناقص است", doctor.getRejectionReason());
        verify(notificationService).notify(any(User.class), any(NotificationType.class),
                any(String.class), any(String.class), any(), any());
    }

    @Test
    @DisplayName("an admin cannot change the status of their own account")
    void adminCannotDisableSelf() {
        assertThrows(ir.ArkByte.hamyar.common.exception.BusinessRuleViolationException.class,
                () -> adminService.updateUserStatus(1L, 1L, null));
    }

    @Test
    @DisplayName("approving a review publishes it with the approving admin")
    void reviewApprovalPublishes() {
        User admin = TestFixtures.user(1L, RoleName.ADMIN);
        User patient = TestFixtures.user(10L, RoleName.PATIENT);
        DoctorReview review = TestFixtures.review(9L, doctor, patient,
                TestFixtures.appointment(501L, patient, doctor, TestFixtures.slot(5L, doctor), null));
        when(reviewRepository.findById(9L)).thenReturn(Optional.of(review));
        when(userRepository.findById(1L)).thenReturn(Optional.of(admin));
        when(reviewRepository.save(any(DoctorReview.class))).thenAnswer(call -> call.getArgument(0));

        AdminReviewSummaryResponse response = adminService.approveReview(1L, 9L);

        assertTrue(response.isApproved());
        assertNotNull(review.getApprovedBy());
        assertEquals(1L, review.getApprovedBy().getId().longValue());
    }
}
