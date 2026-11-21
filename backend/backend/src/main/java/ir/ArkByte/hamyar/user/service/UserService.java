package ir.ArkByte.hamyar.user.service;

import java.time.Clock;
import java.time.Instant;
import java.util.List;

import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import ir.ArkByte.hamyar.appointment.api.dto.AppointmentSummaryResponse;
import ir.ArkByte.hamyar.appointment.api.dto.BookingProposalResponse;
import ir.ArkByte.hamyar.appointment.mapper.AppointmentMapper;
import ir.ArkByte.hamyar.appointment.repository.AppointmentRepository;
import ir.ArkByte.hamyar.appointment.repository.BookingProposalRepository;
import ir.ArkByte.hamyar.assessment.api.dto.AssessmentResponse;
import ir.ArkByte.hamyar.assessment.domain.AiAssessment;
import ir.ArkByte.hamyar.assessment.mapper.AssessmentMapper;
import ir.ArkByte.hamyar.assessment.repository.AiAssessmentRepository;
import ir.ArkByte.hamyar.assessment.service.AssessmentMessages;
import ir.ArkByte.hamyar.audit.service.AuditService;
import ir.ArkByte.hamyar.common.exception.InvalidCredentialsException;
import ir.ArkByte.hamyar.common.exception.ResourceNotFoundException;
import ir.ArkByte.hamyar.doctor.repository.DoctorRepository;
import ir.ArkByte.hamyar.notification.api.dto.FamilyContactResponse;
import ir.ArkByte.hamyar.notification.api.dto.NotificationResponse;
import ir.ArkByte.hamyar.notification.repository.FamilyContactRepository;
import ir.ArkByte.hamyar.notification.service.FamilyContactService;
import ir.ArkByte.hamyar.notification.service.NotificationService;
import ir.ArkByte.hamyar.reminder.api.dto.ReminderResponse;
import ir.ArkByte.hamyar.reminder.mapper.ReminderMapper;
import ir.ArkByte.hamyar.reminder.repository.ReminderRepository;
import ir.ArkByte.hamyar.user.api.dto.ChangePasswordRequest;
import ir.ArkByte.hamyar.user.api.dto.UpdatePreferencesRequest;
import ir.ArkByte.hamyar.user.api.dto.UpdateProfileRequest;
import ir.ArkByte.hamyar.user.api.dto.UserDataExportResponse;
import ir.ArkByte.hamyar.user.api.dto.UserPreferencesResponse;
import ir.ArkByte.hamyar.user.api.dto.UserProfileResponse;
import ir.ArkByte.hamyar.user.domain.User;
import ir.ArkByte.hamyar.user.domain.UserPreference;
import ir.ArkByte.hamyar.user.mapper.UserMapper;
import ir.ArkByte.hamyar.user.repository.RefreshTokenRepository;
import ir.ArkByte.hamyar.user.repository.UserPreferenceRepository;
import ir.ArkByte.hamyar.user.repository.UserRepository;

/**
 * Own account, preferences and privacy operations (Sprint 2: 2.1.5-2.1.8; Sprint 3: 3.1.2-3.1.3;
 * Sprint 4: 4.3.1).
 *
 * <p>Deletion follows ERD section 5: an account with no medical footprint is removed outright
 * (the database cascades its convenience data), while an account referenced by appointments,
 * slots or audit rows is only deactivated so those records keep their integrity.</p>
 */
@Service
@Transactional(readOnly = true)
public class UserService {

    private final UserRepository userRepository;
    private final UserPreferenceRepository preferenceRepository;
    private final RefreshTokenRepository refreshTokenRepository;
    private final DoctorRepository doctorRepository;
    private final ReminderRepository reminderRepository;
    private final AppointmentRepository appointmentRepository;
    private final AiAssessmentRepository assessmentRepository;
    private final BookingProposalRepository proposalRepository;
    private final FamilyContactRepository familyContactRepository;
    private final FamilyContactService familyContactService;
    private final NotificationService notificationService;
    private final PasswordEncoder passwordEncoder;
    private final UserMapper userMapper;
    private final ReminderMapper reminderMapper;
    private final AppointmentMapper appointmentMapper;
    private final AssessmentMapper assessmentMapper;
    private final AuditService auditService;
    private final Clock clock;

    public UserService(UserRepository userRepository, UserPreferenceRepository preferenceRepository,
                       RefreshTokenRepository refreshTokenRepository, DoctorRepository doctorRepository,
                       ReminderRepository reminderRepository, AppointmentRepository appointmentRepository,
                       AiAssessmentRepository assessmentRepository,
                       BookingProposalRepository proposalRepository,
                       FamilyContactRepository familyContactRepository,
                       FamilyContactService familyContactService,
                       NotificationService notificationService, PasswordEncoder passwordEncoder,
                       UserMapper userMapper, ReminderMapper reminderMapper,
                       AppointmentMapper appointmentMapper, AssessmentMapper assessmentMapper,
                       AuditService auditService, Clock clock) {
        this.userRepository = userRepository;
        this.preferenceRepository = preferenceRepository;
        this.refreshTokenRepository = refreshTokenRepository;
        this.doctorRepository = doctorRepository;
        this.reminderRepository = reminderRepository;
        this.appointmentRepository = appointmentRepository;
        this.assessmentRepository = assessmentRepository;
        this.proposalRepository = proposalRepository;
        this.familyContactRepository = familyContactRepository;
        this.familyContactService = familyContactService;
        this.notificationService = notificationService;
        this.passwordEncoder = passwordEncoder;
        this.userMapper = userMapper;
        this.reminderMapper = reminderMapper;
        this.appointmentMapper = appointmentMapper;
        this.assessmentMapper = assessmentMapper;
        this.auditService = auditService;
        this.clock = clock;
    }

    /** Sprint 2: GET /users/me - own profile without the national id. */
    public UserProfileResponse profile(Long userId) {
        return userMapper.toProfile(requireUser(userId));
    }

    /** Sprint 2: PUT /users/me - editable profile fields only. */
    @Transactional
    public UserProfileResponse updateProfile(Long userId, UpdateProfileRequest request) {
        User user = requireUser(userId);
        userMapper.applyProfile(user, request);
        return userMapper.toProfile(userRepository.save(user));
    }

    /**
     * Sprint 3: PUT /users/me/password - verifies the current password, stores the new hash and
     * revokes every refresh token so other devices are signed out ({@code 401 AUTH-001} when the
     * current password is wrong).
     */
    @Transactional
    public void changePassword(Long userId, ChangePasswordRequest request) {
        User user = requireUser(userId);
        if (!passwordEncoder.matches(request.currentPassword(), user.getPasswordHash())) {
            throw new InvalidCredentialsException();
        }
        Instant now = clock.instant();
        auditService.recordActor(userId);
        user.setPasswordHash(passwordEncoder.encode(request.newPassword()));
        user.setPasswordChangedAt(now);
        userRepository.save(user);
        refreshTokenRepository.revokeAllActiveByUserId(userId, now);
    }

    /** Sprint 2: GET /users/me/preferences - defaults are created on first read. */
    @Transactional
    public UserPreferencesResponse preferences(Long userId) {
        return userMapper.toPreferences(preferenceOf(requireUser(userId)));
    }

    /** Sprint 2: PUT /users/me/preferences - whole-object update. */
    @Transactional
    public UserPreferencesResponse updatePreferences(Long userId, UpdatePreferencesRequest request) {
        UserPreference preference = preferenceOf(requireUser(userId));
        userMapper.applyPreferences(preference, request);
        return userMapper.toPreferences(preferenceRepository.save(preference));
    }

    /**
     * Sprint 3: DELETE /users/me - hard delete without a medical footprint, deactivation with one
     * (appointments, slots, reviews or audit entries), always revoking the sessions.
     */
    @Transactional
    public void deleteAccount(Long userId) {
        User user = requireUser(userId);
        auditService.recordActor(userId);
        refreshTokenRepository.revokeAllActiveByUserId(userId, clock.instant());

        boolean hasMedicalFootprint = doctorRepository.findByUserId(userId).isPresent()
                || !appointmentRepository.findByPatientIdOrderByStartAtDesc(userId).isEmpty();
        if (!hasMedicalFootprint) {
            // Deleted explicitly, before the account: family contacts own consent, settings and the
            // delivery log, and removing them here keeps the behaviour independent of whether the
            // schema was created by Flyway (ON DELETE CASCADE) or by Hibernate in tests.
            familyContactRepository.deleteAll(familyContactRepository.findByUserId(userId));
            userRepository.delete(user);
            return;
        }

        user.setActive(false);
        userRepository.save(user);
        reminderRepository.deleteAll(reminderRepository.findByUserIdOrderByCreatedAtDesc(userId));
        assessmentRepository.deleteAll(assessmentRepository.findByUserIdOrderByCreatedAtDesc(userId));
    }

    /** Sprint 4: GET /users/me/data-export - the privacy export of everything the user owns. */
    public UserDataExportResponse dataExport(Long userId) {
        User user = requireUser(userId);
        Instant now = clock.instant();

        UserProfileResponse profile = userMapper.toProfile(user);
        UserPreferencesResponse preferences = userMapper.toPreferences(preferenceOf(user));

        List<ReminderResponse> reminders = reminderRepository
                .findByUserIdOrderByCreatedAtDesc(userId).stream()
                .map(reminder -> reminderMapper.toResponse(reminder, now))
                .toList();
        List<FamilyContactResponse> contacts = familyContactService.list(userId);
        List<AppointmentSummaryResponse> appointments = appointmentRepository
                .findByPatientIdOrderByStartAtDesc(userId).stream()
                .map(appointment -> appointmentMapper.toSummary(appointment, false))
                .toList();
        List<AssessmentResponse> assessments = assessmentRepository
                .findByUserIdOrderByCreatedAtDesc(userId).stream()
                .map(this::exportAssessment)
                .toList();
        List<BookingProposalResponse> proposals = proposalRepository
                .findByUserIdOrderByCreatedAtDesc(userId).stream()
                .map(appointmentMapper::toProposalResponse)
                .toList();
        List<NotificationResponse> notifications = notificationService.export(userId);

        return userMapper.toDataExport(profile, preferences, reminders, contacts, appointments,
                assessments, proposals, notifications);
    }

    private AssessmentResponse exportAssessment(AiAssessment assessment) {
        return assessmentMapper.toResponse(assessment,
                assessment.isEmergency() ? AssessmentMessages.EMERGENCY_MESSAGE : null,
                AssessmentMessages.DISCLAIMER);
    }

    /** The 1:1 preferences row, created with its documented defaults on first use. */
    private UserPreference preferenceOf(User user) {
        return preferenceRepository.findByUserId(user.getId())
                .orElseGet(() -> preferenceRepository.save(new UserPreference(user)));
    }

    private User requireUser(Long userId) {
        return userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("کاربر یافت نشد"));
    }
}
