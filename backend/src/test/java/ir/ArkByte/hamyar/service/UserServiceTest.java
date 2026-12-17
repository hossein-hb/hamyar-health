package ir.ArkByte.hamyar.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Duration;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.ZoneOffset;
import java.util.HexFormat;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

import ir.ArkByte.hamyar.appointment.mapper.AppointmentMapper;
import ir.ArkByte.hamyar.appointment.repository.AppointmentRepository;
import ir.ArkByte.hamyar.appointment.repository.BookingProposalRepository;
import ir.ArkByte.hamyar.assessment.mapper.AssessmentMapper;
import ir.ArkByte.hamyar.assessment.repository.AiAssessmentRepository;
import ir.ArkByte.hamyar.audit.service.AuditService;
import ir.ArkByte.hamyar.auth.api.dto.AuthTokensResponse;
import ir.ArkByte.hamyar.auth.api.dto.LoginRequest;
import ir.ArkByte.hamyar.auth.api.dto.RefreshTokenRequest;
import ir.ArkByte.hamyar.auth.mapper.AuthMapper;
import ir.ArkByte.hamyar.auth.otp.OtpService;
import ir.ArkByte.hamyar.auth.service.AccessTokenStore;
import ir.ArkByte.hamyar.auth.service.AuthService;
import ir.ArkByte.hamyar.auth.service.JwtAccessTokenIssuer;
import ir.ArkByte.hamyar.auth.service.JwtRefreshTokenIssuer;
import ir.ArkByte.hamyar.auth.service.JwtTokenSupport;
import ir.ArkByte.hamyar.auth.service.RefreshTokenRevoker;
import ir.ArkByte.hamyar.common.exception.ForbiddenOperationException;
import ir.ArkByte.hamyar.common.exception.InvalidCredentialsException;
import ir.ArkByte.hamyar.common.exception.InvalidTokenException;
import ir.ArkByte.hamyar.doctor.repository.DoctorRepository;
import ir.ArkByte.hamyar.doctor.repository.SpecialtyRepository;
import ir.ArkByte.hamyar.location.service.AddressService;
import ir.ArkByte.hamyar.payment.repository.DoctorFinancialAccountRepository;
import ir.ArkByte.hamyar.wallet.repository.WalletRepository;
import ir.ArkByte.hamyar.notification.service.NotificationService;
import ir.ArkByte.hamyar.reminder.mapper.ReminderMapper;
import ir.ArkByte.hamyar.reminder.repository.ReminderRepository;
import ir.ArkByte.hamyar.reminder.service.ReminderService;
import ir.ArkByte.hamyar.support.TestFixtures;
import ir.ArkByte.hamyar.user.api.dto.ChangePasswordRequest;
import ir.ArkByte.hamyar.user.api.dto.UpdateProfileRequest;
import ir.ArkByte.hamyar.user.domain.RoleName;
import ir.ArkByte.hamyar.user.domain.RefreshToken;
import ir.ArkByte.hamyar.user.domain.User;
import ir.ArkByte.hamyar.user.mapper.UserMapper;
import ir.ArkByte.hamyar.user.repository.RefreshTokenRepository;
import ir.ArkByte.hamyar.user.repository.RoleRepository;
import ir.ArkByte.hamyar.user.repository.UserPreferenceRepository;
import ir.ArkByte.hamyar.user.repository.UserRepository;
import ir.ArkByte.hamyar.user.service.UserService;

@ExtendWith(MockitoExtension.class)
class UserServiceTest {

    @Mock private UserRepository userRepository;
    @Mock private UserPreferenceRepository preferenceRepository;
    @Mock private RefreshTokenRepository refreshTokenRepository;
    @Mock private AccessTokenStore accessTokenStore;
    @Mock private DoctorRepository doctorRepository;
        @Mock private SpecialtyRepository specialtyRepository;
        @Mock private DoctorFinancialAccountRepository doctorFinancialAccountRepository;
        @Mock private WalletRepository walletRepository;
        @Mock private RoleRepository roleRepository;
    @Mock private ReminderRepository reminderRepository;
    @Mock private AppointmentRepository appointmentRepository;
    @Mock private AiAssessmentRepository assessmentRepository;
    @Mock private BookingProposalRepository proposalRepository;
    @Mock private NotificationService notificationService;
    @Mock private ReminderService reminderService;
    @Mock private UserMapper userMapper;
    @Mock private ReminderMapper reminderMapper;
    @Mock private AppointmentMapper appointmentMapper;
    @Mock private AssessmentMapper assessmentMapper;
    @Mock private AuditService auditService;
        @Mock private OtpService otpService;
        @Mock private AddressService addressService;
        @Mock private RefreshTokenRevoker sessionRevoker;

    private PasswordEncoder passwordEncoder;
    private UserService userService;
        private AuthService authService;
        private JwtRefreshTokenIssuer refreshTokenIssuer;

    @BeforeEach
    void setUp() {
        passwordEncoder = new BCryptPasswordEncoder();
        JwtTokenSupport jwtTokens = new JwtTokenSupport(
                "test-secret-that-is-long-enough-for-hs256",
                tools.jackson.databind.json.JsonMapper.builder().build());
        JwtAccessTokenIssuer accessTokenIssuer = new JwtAccessTokenIssuer(jwtTokens,
                Duration.ofMinutes(15));
        refreshTokenIssuer = new JwtRefreshTokenIssuer(jwtTokens, Duration.ofDays(7));
        Clock clock = Clock.fixed(TestFixtures.NOW, ZoneOffset.UTC);
        userService = new UserService(userRepository, preferenceRepository, refreshTokenRepository,
                accessTokenStore, doctorRepository, reminderRepository, appointmentRepository,
                assessmentRepository, proposalRepository, notificationService, reminderService,
                passwordEncoder, userMapper, reminderMapper, appointmentMapper, assessmentMapper,
                auditService, clock);
        authService = new AuthService(userRepository, roleRepository, preferenceRepository,
                doctorRepository, specialtyRepository, doctorFinancialAccountRepository,
                walletRepository, refreshTokenRepository, passwordEncoder,
                new AuthMapper(new UserMapper()), accessTokenIssuer, refreshTokenIssuer,
                accessTokenStore, sessionRevoker, otpService, auditService, addressService, clock);
    }

    @Test
    @DisplayName("a doctor cannot update the registered profile: 403 AUTH-011 and the user is unchanged")
    void doctorCannotUpdateProfile() {
        User user = TestFixtures.user(1L, RoleName.DOCTOR);
        user.setFullName("دکتر قدیمی");
        user.setPhone("09120000000");
        when(userRepository.findById(1L)).thenReturn(Optional.of(user));

        assertThrows(ForbiddenOperationException.class,
                () -> userService.updateProfile(1L,
                        new UpdateProfileRequest("نام جدید", "09121111111", null)));

        assertEquals("دکتر قدیمی", user.getFullName());
        assertEquals("09120000000", user.getPhone());
        verify(userRepository, never()).save(any());
        verify(userMapper, never()).applyProfile(any(), any());
    }

    @Test
    @DisplayName("a patient can still update the own profile")
    void patientCanUpdateProfile() {
        User user = TestFixtures.user(1L, RoleName.PATIENT);
        when(userRepository.findById(1L)).thenReturn(Optional.of(user));
        when(userRepository.save(user)).thenReturn(user);
        when(userMapper.toProfile(user)).thenReturn(null);

        userService.updateProfile(1L, new UpdateProfileRequest("نام جدید", "09121111111", null));

        verify(userMapper).applyProfile(any(), any());
        verify(userRepository).save(user);
    }

    @Test
    @DisplayName("changing password stores the new password and revokes only that user's sessions")
    void changePasswordRevokesEverySessionForThatUser() {
        User user = TestFixtures.user(1L, RoleName.PATIENT);
        String oldHash = passwordEncoder.encode("OldSecret123");
        user.setPasswordHash(oldHash);
        User other = TestFixtures.user(2L, RoleName.PATIENT);
        String otherHash = other.getPasswordHash();
        String oldRefreshToken = refreshTokenIssuer.issue(user, TestFixtures.NOW);
        RefreshToken oldRefresh = new RefreshToken(user, sha256(oldRefreshToken),
                TestFixtures.NOW.plus(Duration.ofDays(7)));
        when(userRepository.findById(1L)).thenReturn(Optional.of(user));
        when(userRepository.findByEmail("user1@example.com")).thenReturn(Optional.of(user));
        when(refreshTokenRepository.findByTokenHash(sha256(oldRefreshToken)))
                .thenReturn(Optional.of(oldRefresh));
        doAnswer(invocation -> {
            oldRefresh.setRevokedAt(invocation.getArgument(1));
            return 1;
        }).when(refreshTokenRepository).revokeAllActiveByUserId(eq(1L), eq(TestFixtures.NOW));

        userService.changePassword(1L,
                new ChangePasswordRequest("OldSecret123", "NewSecret456"));

        assertNotEquals(oldHash, user.getPasswordHash());
        assertTrue(passwordEncoder.matches("NewSecret456", user.getPasswordHash()));
        assertThrows(InvalidTokenException.class,
                () -> authService.refresh(new RefreshTokenRequest(oldRefreshToken)));
        AuthTokensResponse newSession = authService.login(
                new LoginRequest("user1@example.com", "NewSecret456"));
        assertTrue(passwordEncoder.matches("NewSecret456", user.getPasswordHash()));
        assertNotEquals(oldRefreshToken, newSession.refreshToken());
        assertEquals(otherHash, other.getPasswordHash());
        InOrder order = inOrder(userRepository, refreshTokenRepository, accessTokenStore);
        order.verify(userRepository).save(user);
        order.verify(refreshTokenRepository).revokeAllActiveByUserId(1L, TestFixtures.NOW);
        order.verify(accessTokenStore).revokeAllForUser(1L);
        verify(userRepository, never()).findById(2L);
        verify(refreshTokenRepository, never())
                .revokeAllActiveByUserId(2L, TestFixtures.NOW);
        verify(accessTokenStore, never()).revokeAllForUser(2L);
    }

    @Test
    @DisplayName("wrong current password leaves the password and sessions unchanged")
    void wrongCurrentPasswordDoesNotRevokeSessions() {
        User user = TestFixtures.user(1L, RoleName.PATIENT);
        user.setPasswordHash(passwordEncoder.encode("OldSecret123"));
        when(userRepository.findById(1L)).thenReturn(Optional.of(user));
        String oldHash = user.getPasswordHash();

        assertThrows(InvalidCredentialsException.class,
                () -> userService.changePassword(1L,
                        new ChangePasswordRequest("WrongSecret123", "NewSecret456")));

        assertTrue(passwordEncoder.matches("OldSecret123", user.getPasswordHash()));
        assertEquals(oldHash, user.getPasswordHash());
        verify(userRepository, never()).save(user);
        verify(refreshTokenRepository, never())
                .revokeAllActiveByUserId(1L, TestFixtures.NOW);
        verify(accessTokenStore, never()).revokeAllForUser(1L);
    }

        @Test
        @DisplayName("reading missing preferences returns defaults without writing from a GET")
        void readPreferencesDoesNotCreatePreferenceRow() {
                User user = TestFixtures.user(1L, RoleName.PATIENT);
                when(userRepository.findById(1L)).thenReturn(Optional.of(user));
                when(preferenceRepository.findByUserId(1L)).thenReturn(Optional.empty());

                userService.preferences(1L);

                verify(preferenceRepository, never()).save(any());
        }

        private static String sha256(String rawToken) {
                try {
                        return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                                        .digest(rawToken.getBytes(StandardCharsets.UTF_8)));
                } catch (NoSuchAlgorithmException exception) {
                        throw new IllegalStateException("SHA-256 is not available", exception);
                }
        }
}