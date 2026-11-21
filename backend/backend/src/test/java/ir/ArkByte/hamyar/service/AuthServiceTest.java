package ir.ArkByte.hamyar.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.password.PasswordEncoder;

import ir.ArkByte.hamyar.audit.service.AuditService;
import ir.ArkByte.hamyar.auth.api.dto.AuthTokensResponse;
import ir.ArkByte.hamyar.auth.api.dto.LoginRequest;
import ir.ArkByte.hamyar.auth.api.dto.LogoutRequest;
import ir.ArkByte.hamyar.auth.api.dto.RefreshTokenRequest;
import ir.ArkByte.hamyar.auth.api.dto.RegisterRequest;
import ir.ArkByte.hamyar.auth.mapper.AuthMapper;
import ir.ArkByte.hamyar.auth.otp.OtpService;
import ir.ArkByte.hamyar.auth.service.AccessTokenStore;
import ir.ArkByte.hamyar.auth.service.AuthService;
import ir.ArkByte.hamyar.auth.service.JwtAccessTokenIssuer;
import ir.ArkByte.hamyar.common.exception.AccountDisabledException;
import ir.ArkByte.hamyar.common.exception.AccountLockedException;
import ir.ArkByte.hamyar.common.exception.InvalidCredentialsException;
import ir.ArkByte.hamyar.common.exception.InvalidTokenException;
import ir.ArkByte.hamyar.doctor.domain.Doctor;
import ir.ArkByte.hamyar.doctor.domain.DoctorVerificationStatus;
import ir.ArkByte.hamyar.doctor.repository.DoctorRepository;
import ir.ArkByte.hamyar.doctor.repository.SpecialtyRepository;
import ir.ArkByte.hamyar.location.service.AddressService;
import ir.ArkByte.hamyar.support.TestFixtures;
import ir.ArkByte.hamyar.user.domain.RefreshToken;
import ir.ArkByte.hamyar.user.domain.Role;
import ir.ArkByte.hamyar.user.domain.RoleName;
import ir.ArkByte.hamyar.user.domain.User;
import ir.ArkByte.hamyar.user.mapper.UserMapper;
import ir.ArkByte.hamyar.user.repository.RefreshTokenRepository;
import ir.ArkByte.hamyar.user.repository.RoleRepository;
import ir.ArkByte.hamyar.user.repository.UserPreferenceRepository;
import ir.ArkByte.hamyar.user.repository.UserRepository;

/**
 * Registration and login rules of {@link AuthService}, especially the lock-out of ERD D16.
 */
@ExtendWith(MockitoExtension.class)
class AuthServiceTest {

    private static final Instant NOW = TestFixtures.NOW;

    @Mock private UserRepository userRepository;
    @Mock private RoleRepository roleRepository;
    @Mock private UserPreferenceRepository userPreferenceRepository;
    @Mock private DoctorRepository doctorRepository;
    @Mock private SpecialtyRepository specialtyRepository;
    @Mock private RefreshTokenRepository refreshTokenRepository;
    @Mock private PasswordEncoder passwordEncoder;
    @Mock private AuditService auditService;
    @Mock private AddressService addressService;
    @Mock private AccessTokenStore accessTokenStore;
    @Mock private OtpService otpService;

    private AuthService authService;

    @BeforeEach
    void setUp() {
        authService = new AuthService(userRepository, roleRepository, userPreferenceRepository,
                doctorRepository, specialtyRepository, refreshTokenRepository, passwordEncoder,
                new AuthMapper(new UserMapper()),
                new JwtAccessTokenIssuer("test-secret-that-is-long-enough-for-hs256",
                        tools.jackson.databind.json.JsonMapper.builder().build()),
                accessTokenStore, otpService, auditService, addressService,
                Clock.fixed(NOW, ZoneOffset.UTC));
        lenient().when(refreshTokenRepository.save(any())).thenAnswer(call -> call.getArgument(0));
    }

    @Test
    @DisplayName("the third step creates the account, consumes the token and returns tokens")
    void registerCreatesAccountAndTokens() {
        Role role = TestFixtures.role(RoleName.PATIENT);
        User saved = TestFixtures.user(7L, RoleName.PATIENT);
        when(roleRepository.findByName(RoleName.PATIENT)).thenReturn(Optional.of(role));
        when(passwordEncoder.encode("secret123")).thenReturn("hashed");
        when(userRepository.save(any(User.class))).thenReturn(saved);

        AuthTokensResponse response = authService.register(new RegisterRequest("New@Example.com ",
                "secret123", "کاربر جدید", "0012345678", "09120000000", RoleName.PATIENT,
                LocalDate.of(1990, 1, 1), "signup-token"));

        verify(otpService).requireToken("new@example.com", "signup-token",
                ir.ArkByte.hamyar.auth.otp.OtpScope.REGISTRATION);
        verify(otpService).consumeToken("new@example.com", "signup-token",
                ir.ArkByte.hamyar.auth.otp.OtpScope.REGISTRATION);
        verify(accessTokenStore).store(anyString(), any());
        assertEquals("Bearer", response.tokenType());
        assertNotNull(response.accessToken());
        assertFalse(response.refreshToken().isBlank());
        assertEquals("user7@example.com", response.user().email());
        verify(userPreferenceRepository).save(any());
    }

    @Test
    @DisplayName("login resets the failure counter after a correct password")
    void loginResetsCounters() {
        User user = TestFixtures.user(1L, RoleName.PATIENT);
        user.setFailedLoginAttempts(3);
        when(userRepository.findByEmail("user1@example.com")).thenReturn(Optional.of(user));
        when(passwordEncoder.matches("secret123", user.getPasswordHash())).thenReturn(true);

        AuthTokensResponse response = authService.login(new LoginRequest("user1@example.com",
                "secret123"));

        assertEquals(0, user.getFailedLoginAttempts().intValue());
        assertNotNull(user.getLastLoginAt());
        assertEquals(1L, response.user().id().longValue());
    }

    @Test
    @DisplayName("a wrong password increments the failure counter")
    void wrongPasswordIsCounted() {
        User user = TestFixtures.user(1L, RoleName.PATIENT);
        user.setFailedLoginAttempts(1);
        when(userRepository.findByEmail(anyString())).thenReturn(Optional.of(user));
        when(passwordEncoder.matches(anyString(), anyString())).thenReturn(false);

        assertThrows(InvalidCredentialsException.class,
                () -> authService.login(new LoginRequest("user1@example.com", "wrong-pass")));

        assertEquals(2, user.getFailedLoginAttempts().intValue());
    }

    @Test
    @DisplayName("the fifth failure locks the account for the documented window")
    void fifthFailureLocksTheAccount() {
        User user = TestFixtures.user(1L, RoleName.PATIENT);
        user.setFailedLoginAttempts(4);
        when(userRepository.findByEmail(anyString())).thenReturn(Optional.of(user));
        when(passwordEncoder.matches(anyString(), anyString())).thenReturn(false);

        assertThrows(AccountLockedException.class,
                () -> authService.login(new LoginRequest("user1@example.com", "wrong-pass")));

        assertNotNull(user.getLockedUntil());
        assertTrue(user.getLockedUntil().isAfter(NOW));
        assertTrue(user.getLockedUntil().isBefore(NOW.plusSeconds(16 * 60)));
    }

    @Test
    @DisplayName("refresh does not bypass the lock of ERD D16")
    void lockedAccountCannotRefresh() {
        User user = TestFixtures.user(1L, RoleName.PATIENT);
        user.setLockedUntil(NOW.plusSeconds(600));
        RefreshToken token = new RefreshToken(user, "hash", NOW.plusSeconds(3600));
        when(refreshTokenRepository.findByTokenHash(anyString())).thenReturn(Optional.of(token));

        assertThrows(AccountLockedException.class,
                () -> authService.refresh(new RefreshTokenRequest("raw-token")));
    }

    @Test
    @DisplayName("logout of an unknown refresh token is rejected, not silently accepted")
    void logoutRejectsUnknownToken() {
        when(refreshTokenRepository.findByTokenHash(anyString())).thenReturn(Optional.empty());

        assertThrows(InvalidTokenException.class,
                () -> authService.logout(1L, new LogoutRequest("unknown-token")));
    }

    @Test
    @DisplayName("a doctor whose profile is still PENDING cannot log in")
    void pendingDoctorCannotLogin() {
        User user = TestFixtures.user(1L, RoleName.DOCTOR);
        when(userRepository.findByEmail(anyString())).thenReturn(Optional.of(user));
        when(passwordEncoder.matches(anyString(), anyString())).thenReturn(true);
        when(doctorRepository.findByUserId(1L)).thenReturn(Optional.of(
                TestFixtures.doctor(5L, user, TestFixtures.specialty(4, "قلب و عروق"))));

        assertThrows(AccountDisabledException.class,
                () -> authService.login(new LoginRequest("user1@example.com", "secret123")));
        // No session is created for an unapproved account.
        verify(accessTokenStore, never()).store(anyString(), any());
        verify(refreshTokenRepository, never()).save(any());
    }

    @Test
    @DisplayName("a verified doctor logs in normally")
    void verifiedDoctorCanLogin() {
        User user = TestFixtures.user(1L, RoleName.DOCTOR);
        Doctor doctor = TestFixtures.doctor(5L, user, TestFixtures.specialty(4, "قلب و عروق"));
        doctor.setVerificationStatus(DoctorVerificationStatus.VERIFIED);
        when(userRepository.findByEmail(anyString())).thenReturn(Optional.of(user));
        when(passwordEncoder.matches(anyString(), anyString())).thenReturn(true);
        when(doctorRepository.findByUserId(1L)).thenReturn(Optional.of(doctor));

        AuthTokensResponse response = authService.login(
                new LoginRequest("user1@example.com", "secret123"));

        assertEquals("Bearer", response.tokenType());
        verify(accessTokenStore).store(anyString(), any());
    }

    @Test
    @DisplayName("a locked account is rejected before the password is checked")
    void lockedAccountCannotLogin() {
        User user = TestFixtures.user(1L, RoleName.PATIENT);
        user.setLockedUntil(NOW.plusSeconds(600));
        when(userRepository.findByEmail(anyString())).thenReturn(Optional.of(user));

        assertThrows(AccountLockedException.class,
                () -> authService.login(new LoginRequest("user1@example.com", "secret123")));
    }
}
