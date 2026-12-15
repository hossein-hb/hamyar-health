package ir.ArkByte.hamyar.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.HexFormat;
import java.util.Optional;

import org.mockito.ArgumentCaptor;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.password.PasswordEncoder;

import ir.ArkByte.hamyar.audit.service.AuditService;
import ir.ArkByte.hamyar.auth.api.dto.AuthTokensResponse;
import ir.ArkByte.hamyar.auth.api.dto.DoctorRegisterRequest;
import ir.ArkByte.hamyar.auth.api.dto.LoginRequest;
import ir.ArkByte.hamyar.auth.api.dto.LogoutRequest;
import ir.ArkByte.hamyar.auth.api.dto.RefreshTokenRequest;
import ir.ArkByte.hamyar.auth.api.dto.RegisterRequest;
import ir.ArkByte.hamyar.auth.api.dto.ResetPasswordRequest;
import ir.ArkByte.hamyar.auth.mapper.AuthMapper;
import ir.ArkByte.hamyar.auth.otp.OtpService;
import ir.ArkByte.hamyar.auth.service.AccessTokenStore;
import ir.ArkByte.hamyar.auth.service.AuthService;
import ir.ArkByte.hamyar.auth.service.JwtAccessTokenIssuer;
import ir.ArkByte.hamyar.auth.service.JwtRefreshTokenIssuer;
import ir.ArkByte.hamyar.auth.service.JwtTokenSupport;
import ir.ArkByte.hamyar.auth.service.RefreshTokenRevoker;
import ir.ArkByte.hamyar.common.exception.AccountDisabledException;
import ir.ArkByte.hamyar.common.exception.AccountLockedException;
import ir.ArkByte.hamyar.common.exception.InvalidCredentialsException;
import ir.ArkByte.hamyar.common.exception.InvalidTokenException;
import ir.ArkByte.hamyar.doctor.domain.Doctor;
import ir.ArkByte.hamyar.doctor.domain.DoctorVerificationStatus;
import ir.ArkByte.hamyar.payment.domain.DoctorFinancialAccount;
import ir.ArkByte.hamyar.payment.repository.DoctorFinancialAccountRepository;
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
import ir.ArkByte.hamyar.wallet.domain.Wallet;
import ir.ArkByte.hamyar.wallet.repository.WalletRepository;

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
    @Mock private DoctorFinancialAccountRepository doctorFinancialAccountRepository;
    @Mock private WalletRepository walletRepository;
    @Mock private RefreshTokenRepository refreshTokenRepository;
    @Mock private PasswordEncoder passwordEncoder;
    @Mock private AuditService auditService;
    @Mock private AddressService addressService;
    @Mock private AccessTokenStore accessTokenStore;
    @Mock private RefreshTokenRevoker sessionRevoker;
    @Mock private OtpService otpService;

    private JwtAccessTokenIssuer accessTokenIssuer;
    private JwtRefreshTokenIssuer refreshTokenIssuer;
    private AuthService authService;

    @BeforeEach
    void setUp() {
        JwtTokenSupport jwtTokens = new JwtTokenSupport(
                "test-secret-that-is-long-enough-for-hs256",
                tools.jackson.databind.json.JsonMapper.builder().build());
        accessTokenIssuer = new JwtAccessTokenIssuer(jwtTokens, Duration.ofMinutes(15));
        refreshTokenIssuer = new JwtRefreshTokenIssuer(jwtTokens, Duration.ofDays(7));
        authService = new AuthService(userRepository, roleRepository, userPreferenceRepository,
                doctorRepository, specialtyRepository, doctorFinancialAccountRepository,
                walletRepository, refreshTokenRepository, passwordEncoder,
                new AuthMapper(new UserMapper()), accessTokenIssuer, refreshTokenIssuer,
                accessTokenStore, sessionRevoker, otpService, auditService, addressService,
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
        verify(accessTokenStore).store(anyString(), any(), any());
        assertEquals("Bearer", response.tokenType());
        assertNotNull(response.accessToken());
        assertFalse(response.refreshToken().isBlank());
        assertEquals("user7@example.com", response.user().email());
        verify(userPreferenceRepository).save(any());
        ArgumentCaptor<Wallet> wallet = ArgumentCaptor.forClass(Wallet.class);
        verify(walletRepository).save(wallet.capture());
        assertEquals(saved, wallet.getValue().getUser());
        assertEquals(0, wallet.getValue().getBalance().compareTo(java.math.BigDecimal.ZERO));
    }

    @Test
    @DisplayName("patient registration fails before token consumption if wallet provisioning fails")
    void patientRegistrationPropagatesWalletProvisioningFailure() {
        Role role = TestFixtures.role(RoleName.PATIENT);
        when(roleRepository.findByName(RoleName.PATIENT)).thenReturn(Optional.of(role));
        when(passwordEncoder.encode("secret123")).thenReturn("hashed");
        when(userRepository.save(any(User.class))).thenReturn(TestFixtures.user(7L, RoleName.PATIENT));
        when(walletRepository.save(any(Wallet.class)))
                .thenThrow(new IllegalStateException("wallet provisioning failure"));

        assertThrows(IllegalStateException.class, () -> authService.register(new RegisterRequest(
                "New@Example.com ", "secret123", "کاربر جدید", "0012345678", "09120000000",
                RoleName.PATIENT, LocalDate.of(1990, 1, 1), "signup-token")));

        verify(otpService, never()).consumeToken(anyString(), anyString(), any());
    }

    @Test
    @DisplayName("doctor registration creates a zeroed account without approving the profile")
    void doctorRegistrationCreatesPendingFinancialAccount() {
        Role doctorRole = TestFixtures.role(RoleName.DOCTOR);
        User savedUser = TestFixtures.user(8L, RoleName.DOCTOR);
        when(specialtyRepository.findById(4)).thenReturn(Optional.of(
                TestFixtures.specialty(4, "قلب و عروق")));
        when(roleRepository.findByName(RoleName.DOCTOR)).thenReturn(Optional.of(doctorRole));
        when(passwordEncoder.encode("secret123")).thenReturn("hashed");
        when(userRepository.save(any(User.class))).thenReturn(savedUser);
        when(doctorRepository.save(any(Doctor.class))).thenAnswer(invocation -> invocation.getArgument(0));

        authService.registerDoctor(new DoctorRegisterRequest("doctor@example.com", "secret123",
                "دکتر", "0012345678", "09120000000", LocalDate.of(1980, 1, 1), 4,
                "LIC-54321", null, null, null, null, null, "signup-token"));

        ArgumentCaptor<DoctorFinancialAccount> account =
                ArgumentCaptor.forClass(DoctorFinancialAccount.class);
        verify(doctorFinancialAccountRepository).save(account.capture());
        assertEquals(savedUser, account.getValue().getDoctor().getUser());
        assertEquals(0, account.getValue().getAvailableBalance().compareTo(java.math.BigDecimal.ZERO));
        assertEquals(0, account.getValue().getOutstandingDebt().compareTo(java.math.BigDecimal.ZERO));
        assertEquals(DoctorVerificationStatus.PENDING,
                account.getValue().getDoctor().getVerificationStatus());
    }

    @Test
    @DisplayName("doctor registration propagates financial account provisioning failures")
    void doctorRegistrationPropagatesAccountProvisioningFailure() {
        when(specialtyRepository.findById(4)).thenReturn(Optional.of(
                TestFixtures.specialty(4, "قلب و عروق")));
        when(roleRepository.findByName(RoleName.DOCTOR))
                .thenReturn(Optional.of(TestFixtures.role(RoleName.DOCTOR)));
        when(passwordEncoder.encode("secret123")).thenReturn("hashed");
        when(userRepository.save(any(User.class)))
                .thenReturn(TestFixtures.user(8L, RoleName.DOCTOR));
        when(doctorRepository.save(any(Doctor.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(doctorFinancialAccountRepository.save(any(DoctorFinancialAccount.class)))
                .thenThrow(new IllegalStateException("account provisioning failure"));

        assertThrows(IllegalStateException.class, () -> authService.registerDoctor(
                new DoctorRegisterRequest("doctor@example.com", "secret123", "دکتر",
                        "0012345678", "09120000000", LocalDate.of(1980, 1, 1), 4,
                        "LIC-54321", null, null, null, null, null, "signup-token")));

        verify(otpService, never()).consumeToken(anyString(), anyString(), any());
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
        String raw = refreshTokenIssuer.issue(user, NOW);
        RefreshToken token = new RefreshToken(user, sha256(raw), NOW.plus(Duration.ofDays(7)));
        when(refreshTokenRepository.findByTokenHash(sha256(raw))).thenReturn(Optional.of(token));

        assertThrows(AccountLockedException.class,
                () -> authService.refresh(new RefreshTokenRequest(raw)));
    }

    @Test
    @DisplayName("refresh rotates the pair: the presented row is revoked and a new hash is stored")
    void refreshRotatesTheToken() {
        User user = TestFixtures.user(1L, RoleName.PATIENT);
        String raw = refreshTokenIssuer.issue(user, NOW);
        RefreshToken stored = new RefreshToken(user, sha256(raw), NOW.plus(Duration.ofDays(7)));
        when(refreshTokenRepository.findByTokenHash(sha256(raw))).thenReturn(Optional.of(stored));

        AuthTokensResponse response = authService.refresh(new RefreshTokenRequest(raw));

        assertNotNull(stored.getRevokedAt());
        assertNotEquals(raw, response.refreshToken());
        assertEquals(900, response.expiresIn());
        ArgumentCaptor<RefreshToken> saved = ArgumentCaptor.forClass(RefreshToken.class);
        verify(refreshTokenRepository, times(2)).save(saved.capture());
        assertTrue(saved.getAllValues().stream()
                .anyMatch(token -> token.getTokenHash().equals(sha256(response.refreshToken()))),
                "the new refresh token must be stored hashed");
        verify(accessTokenStore).store(anyString(), any(), any());
    }

    @Test
    @DisplayName("an expired refresh token is rejected without minting a new pair")
    void expiredRefreshTokenIsRejected() {
        User user = TestFixtures.user(1L, RoleName.PATIENT);
        String raw = refreshTokenIssuer.issue(user, NOW);
        RefreshToken stored = new RefreshToken(user, sha256(raw), NOW.minusSeconds(1));
        when(refreshTokenRepository.findByTokenHash(sha256(raw))).thenReturn(Optional.of(stored));

        assertThrows(InvalidTokenException.class,
                () -> authService.refresh(new RefreshTokenRequest(raw)));
        verify(refreshTokenRepository, never()).save(any());
    }

    @Test
    @DisplayName("a revoked refresh token cannot be replayed")
    void revokedRefreshTokenIsRejected() {
        User user = TestFixtures.user(1L, RoleName.PATIENT);
        String raw = refreshTokenIssuer.issue(user, NOW);
        RefreshToken stored = new RefreshToken(user, sha256(raw), NOW.plus(Duration.ofDays(7)));
        stored.setRevokedAt(NOW.minusSeconds(60));
        when(refreshTokenRepository.findByTokenHash(sha256(raw))).thenReturn(Optional.of(stored));

        assertThrows(InvalidTokenException.class,
                () -> authService.refresh(new RefreshTokenRequest(raw)));
        verify(refreshTokenRepository, never()).save(any());
    }

    @Test
    @DisplayName("an access token cannot be presented as a refresh token")
    void accessTokenIsNotAcceptedAsARefreshToken() {
        User user = TestFixtures.user(1L, RoleName.PATIENT);
        String accessToken = accessTokenIssuer.issue(user, NOW);

        assertThrows(InvalidTokenException.class,
                () -> authService.refresh(new RefreshTokenRequest(accessToken)));
        verify(refreshTokenRepository, never()).findByTokenHash(anyString());
    }

    @Test
    @DisplayName("a refresh token does not refresh another account's session")
    void refreshTokenOfAnotherAccountIsRejected() {
        User owner = TestFixtures.user(1L, RoleName.PATIENT);
        User other = TestFixtures.user(2L, RoleName.PATIENT);
        String raw = refreshTokenIssuer.issue(owner, NOW);
        RefreshToken stored = new RefreshToken(other, sha256(raw), NOW.plus(Duration.ofDays(7)));
        when(refreshTokenRepository.findByTokenHash(sha256(raw))).thenReturn(Optional.of(stored));

        assertThrows(InvalidTokenException.class,
                () -> authService.refresh(new RefreshTokenRequest(raw)));
    }

    @Test
    @DisplayName("a password reset revokes every refresh token and every access token")
    void passwordResetRevokesEverySession() {
        User user = TestFixtures.user(1L, RoleName.PATIENT);
        when(userRepository.findByEmail("user1@example.com")).thenReturn(Optional.of(user));
        when(passwordEncoder.encode("new-secret")).thenReturn("new-hash");

        authService.resetPassword(
                new ResetPasswordRequest("user1@example.com", "reset-token", "new-secret"));

        assertEquals("new-hash", user.getPasswordHash());
        assertEquals(NOW, user.getPasswordChangedAt());
        verify(refreshTokenRepository).revokeAllActiveByUserId(1L, NOW);
        verify(accessTokenStore).revokeAllForUser(1L);
    }

    /** SHA-256 hex of a refresh token: the form the database stores (ERD D30). */
    private static String sha256(String rawToken) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest(rawToken.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 is not available", exception);
        }
    }

    @Test
    @DisplayName("logout of an unknown refresh token is rejected, not silently accepted")
    void logoutRejectsUnknownToken() {
        when(refreshTokenRepository.findByTokenHash(anyString())).thenReturn(Optional.empty());

                assertThrows(InvalidTokenException.class,
                                () -> authService.logout(1L, new LogoutRequest("unknown-token"), "access-token"));
                verify(accessTokenStore, never()).revokeForUser(any(), anyString());
                verify(accessTokenStore, never()).revokeAllForUser(any());
        }

        @Test
        @DisplayName("logout with a refresh token revokes only that refresh and access session")
        void logoutRevokesOneSession() {
                User user = TestFixtures.user(1L, RoleName.PATIENT);
                String raw = refreshTokenIssuer.issue(user, NOW);
                RefreshToken stored = new RefreshToken(user, sha256(raw), NOW.plus(Duration.ofDays(7)));
                when(refreshTokenRepository.findByTokenHash(sha256(raw))).thenReturn(Optional.of(stored));

                authService.logout(1L, new LogoutRequest(raw), "access-token");

                assertEquals(NOW, stored.getRevokedAt());
                verify(refreshTokenRepository).save(stored);
                verify(accessTokenStore).revokeForUser(1L, "access-token");
                verify(refreshTokenRepository, never()).revokeAllActiveByUserId(any(), any());
                verify(accessTokenStore, never()).revokeAllForUser(any());
        }

        @Test
        @DisplayName("logout without a refresh token revokes every account session")
        void logoutWithoutRefreshTokenRevokesAllSessions() {
                authService.logout(1L, null, "access-token");

                verify(refreshTokenRepository).revokeAllActiveByUserId(1L, NOW);
                verify(accessTokenStore).revokeAllForUser(1L);
                verify(accessTokenStore, never()).revokeForUser(any(), anyString());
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
        verify(accessTokenStore, never()).store(anyString(), any(), any());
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
        verify(accessTokenStore).store(anyString(), any(), any());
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
