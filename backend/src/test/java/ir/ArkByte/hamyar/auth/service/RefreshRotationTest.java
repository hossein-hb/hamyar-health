package ir.ArkByte.hamyar.auth.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.HexFormat;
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
import ir.ArkByte.hamyar.auth.api.dto.RefreshTokenRequest;
import ir.ArkByte.hamyar.auth.mapper.AuthMapper;
import ir.ArkByte.hamyar.auth.otp.OtpService;
import ir.ArkByte.hamyar.common.exception.InvalidTokenException;
import ir.ArkByte.hamyar.doctor.repository.DoctorRepository;
import ir.ArkByte.hamyar.doctor.repository.SpecialtyRepository;
import ir.ArkByte.hamyar.location.service.AddressService;
import ir.ArkByte.hamyar.payment.repository.DoctorFinancialAccountRepository;
import ir.ArkByte.hamyar.wallet.repository.WalletRepository;
import ir.ArkByte.hamyar.support.TestFixtures;
import ir.ArkByte.hamyar.user.domain.RefreshToken;
import ir.ArkByte.hamyar.user.domain.RoleName;
import ir.ArkByte.hamyar.user.domain.User;
import ir.ArkByte.hamyar.user.mapper.UserMapper;
import ir.ArkByte.hamyar.user.repository.RefreshTokenRepository;
import ir.ArkByte.hamyar.user.repository.RoleRepository;
import ir.ArkByte.hamyar.user.repository.UserPreferenceRepository;
import ir.ArkByte.hamyar.user.repository.UserRepository;

/**
 * Rotation, reuse detection and the grace window of {@code POST /auth/refresh} (ERD D30).
 *
 * <p>Rotation is the only place where a long-lived credential becomes a new one, so it has two
 * failure modes that must not be confused: a token that the same browser presented twice by accident
 * (a second tab, a double submit) and a token that a thief replays long after it was rotated.</p>
 */
@ExtendWith(MockitoExtension.class)
class RefreshRotationTest {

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
    @Mock private AccessTokenStore accessTokenStore;
    @Mock private RefreshTokenRevoker sessionRevoker;
    @Mock private OtpService otpService;
    @Mock private AuditService auditService;
    @Mock private AddressService addressService;

    private JwtRefreshTokenIssuer refreshTokenIssuer;
    private AuthService authService;

    @BeforeEach
    void setUp() {
        JwtTokenSupport jwtTokens = new JwtTokenSupport(
                "test-secret-that-is-long-enough-for-hs256",
                tools.jackson.databind.json.JsonMapper.builder().build());
        refreshTokenIssuer = new JwtRefreshTokenIssuer(jwtTokens, Duration.ofDays(7));
        authService = new AuthService(userRepository, roleRepository, userPreferenceRepository,
                doctorRepository, specialtyRepository, doctorFinancialAccountRepository,
                walletRepository, refreshTokenRepository, passwordEncoder,
                new AuthMapper(new UserMapper()), new JwtAccessTokenIssuer(jwtTokens,
                        Duration.ofMinutes(15)), refreshTokenIssuer, accessTokenStore,
                sessionRevoker, otpService, auditService, addressService,
                Clock.fixed(NOW, ZoneOffset.UTC));
        lenient().when(refreshTokenRepository.save(any())).thenAnswer(call -> call.getArgument(0));
    }

    @Test
    @DisplayName("rotation revokes the presented row and issues a different refresh token")
    void rotationRevokesThePresentedRow() {
        User user = TestFixtures.user(1L, RoleName.PATIENT);
        String raw = refreshTokenIssuer.issue(user, NOW);
        RefreshToken stored = new RefreshToken(user, sha256(raw), NOW.plus(Duration.ofDays(7)));
        when(refreshTokenRepository.findByTokenHash(sha256(raw))).thenReturn(Optional.of(stored));

        AuthTokensResponse response = authService.refresh(new RefreshTokenRequest(raw));

        assertEquals(NOW, stored.getRevokedAt());
        assertNotNull(response.refreshToken());
        assertEquals(NOW.plusSeconds(900), NOW.plusSeconds(response.expiresIn()));
        verify(accessTokenStore).store(anyString(), any(), any());
        verify(sessionRevoker, never()).revokeEverySession(any(), any());
    }

    @Test
    @DisplayName("a replayed token older than the grace window ends every session of the account")
    void replayAfterTheGraceEndsEverySession() {
        User user = TestFixtures.user(1L, RoleName.PATIENT);
        String raw = refreshTokenIssuer.issue(user, NOW);
        RefreshToken stored = new RefreshToken(user, sha256(raw), NOW.plus(Duration.ofDays(7)));
        stored.setRevokedAt(NOW.minus(AuthService.ROTATION_GRACE).minusSeconds(1));
        when(refreshTokenRepository.findByTokenHash(sha256(raw))).thenReturn(Optional.of(stored));

        assertThrows(InvalidTokenException.class,
                () -> authService.refresh(new RefreshTokenRequest(raw)));

        verify(sessionRevoker).revokeEverySession(1L, NOW);
        verify(accessTokenStore, never()).store(anyString(), any(), any());
    }

    @Test
    @DisplayName("a token replayed inside the grace window is refused without ending the new session")
    void replayInsideTheGraceKeepsTheFreshSession() {
        User user = TestFixtures.user(1L, RoleName.PATIENT);
        String raw = refreshTokenIssuer.issue(user, NOW);
        RefreshToken stored = new RefreshToken(user, sha256(raw), NOW.plus(Duration.ofDays(7)));
        stored.setRevokedAt(NOW.minusSeconds(5));
        when(refreshTokenRepository.findByTokenHash(sha256(raw))).thenReturn(Optional.of(stored));

        assertThrows(InvalidTokenException.class,
                () -> authService.refresh(new RefreshTokenRequest(raw)));

        verify(sessionRevoker, never()).revokeEverySession(any(), any());
        verify(accessTokenStore, never()).revokeAllForUser(any());
        verify(accessTokenStore, never()).store(anyString(), any(), any());
    }

    @Test
    @DisplayName("an expired refresh row is refused even when it was never revoked")
    void expiredRowIsRefused() {
        User user = TestFixtures.user(1L, RoleName.PATIENT);
        String raw = refreshTokenIssuer.issue(user, NOW);
        RefreshToken stored = new RefreshToken(user, sha256(raw), NOW.minusSeconds(1));
        when(refreshTokenRepository.findByTokenHash(sha256(raw))).thenReturn(Optional.of(stored));

        assertThrows(InvalidTokenException.class,
                () -> authService.refresh(new RefreshTokenRequest(raw)));

        verify(sessionRevoker, never()).revokeEverySession(any(), any());
    }

    @Test
    @DisplayName("a disabled account cannot rotate its refresh token")
    void disabledAccountCannotRefresh() {
        User user = TestFixtures.user(1L, RoleName.PATIENT);
        user.setActive(false);
        String raw = refreshTokenIssuer.issue(user, NOW);
        RefreshToken stored = new RefreshToken(user, sha256(raw), NOW.plus(Duration.ofDays(7)));
        when(refreshTokenRepository.findByTokenHash(sha256(raw))).thenReturn(Optional.of(stored));

        assertThrows(ir.ArkByte.hamyar.common.exception.AccountDisabledException.class,
                () -> authService.refresh(new RefreshTokenRequest(raw)));

        verify(accessTokenStore, never()).store(anyString(), any(), any());
    }

    /** SHA-256 hex of a refresh token: the only form that reaches the database (ERD D30). */
    private static String sha256(String rawToken) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest(rawToken.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 is not available", exception);
        }
    }
}
