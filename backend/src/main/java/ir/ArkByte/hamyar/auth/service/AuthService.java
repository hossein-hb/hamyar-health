package ir.ArkByte.hamyar.auth.service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;
import java.util.Locale;

import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import ir.ArkByte.hamyar.audit.service.AuditService;
import ir.ArkByte.hamyar.auth.api.dto.AuthTokensResponse;
import ir.ArkByte.hamyar.auth.api.dto.DoctorRegisterRequest;
import ir.ArkByte.hamyar.auth.api.dto.LoginRequest;
import ir.ArkByte.hamyar.auth.api.dto.LogoutRequest;
import ir.ArkByte.hamyar.auth.api.dto.RefreshTokenRequest;
import ir.ArkByte.hamyar.auth.api.dto.RegisterRequest;
import ir.ArkByte.hamyar.auth.mapper.AuthMapper;
import ir.ArkByte.hamyar.common.exception.AccountDisabledException;
import ir.ArkByte.hamyar.common.exception.AccountLockedException;
import ir.ArkByte.hamyar.common.exception.ConflictException;
import ir.ArkByte.hamyar.common.exception.InvalidCredentialsException;
import ir.ArkByte.hamyar.common.exception.InvalidTokenException;
import ir.ArkByte.hamyar.common.exception.ResourceNotFoundException;
import ir.ArkByte.hamyar.doctor.domain.Doctor;
import ir.ArkByte.hamyar.doctor.domain.Specialty;
import ir.ArkByte.hamyar.doctor.repository.DoctorRepository;
import ir.ArkByte.hamyar.doctor.repository.SpecialtyRepository;
import ir.ArkByte.hamyar.user.domain.RefreshToken;
import ir.ArkByte.hamyar.user.domain.Role;
import ir.ArkByte.hamyar.user.domain.RoleName;
import ir.ArkByte.hamyar.user.domain.User;
import ir.ArkByte.hamyar.user.domain.UserPreference;
import ir.ArkByte.hamyar.user.repository.RefreshTokenRepository;
import ir.ArkByte.hamyar.user.repository.RoleRepository;
import ir.ArkByte.hamyar.user.repository.UserPreferenceRepository;
import ir.ArkByte.hamyar.user.repository.UserRepository;

/**
 * Registration, login, token rotation and logout (Sprint 2: 2.1.1-2.1.4; Sprint 3: 3.1.1).
 *
 * <p>Security rules implemented here come from ERD D15, D16 and D30: passwords are BCrypt hashes,
 * the national id is normalised to ASCII and never returned, five consecutive failures lock the
 * account for 15 minutes, and only the SHA-256 hash of a refresh token is stored so logout and
 * rotation can revoke it server-side.</p>
 */
@Service
public class AuthService {

    /** Failed logins before the account is locked (ERD D16). */
    static final int MAX_FAILED_ATTEMPTS = 5;
    /** Lock duration after the fifth failure (ERD D16). */
    static final Duration LOCK_DURATION = Duration.ofMinutes(15);
    /** Refresh-token lifetime documented by API v2. */
    static final Duration REFRESH_TOKEN_TTL = Duration.ofDays(7);

    private static final SecureRandom RANDOM = new SecureRandom();
    private static final Base64.Encoder BASE64_URL = Base64.getUrlEncoder().withoutPadding();

    private final UserRepository userRepository;
    private final RoleRepository roleRepository;
    private final UserPreferenceRepository userPreferenceRepository;
    private final DoctorRepository doctorRepository;
    private final SpecialtyRepository specialtyRepository;
    private final RefreshTokenRepository refreshTokenRepository;
    private final PasswordEncoder passwordEncoder;
    private final AuthMapper authMapper;
    private final JwtAccessTokenIssuer accessTokenIssuer;
    private final AuditService auditService;
    private final Clock clock;

    public AuthService(UserRepository userRepository, RoleRepository roleRepository,
                       UserPreferenceRepository userPreferenceRepository, DoctorRepository doctorRepository,
                       SpecialtyRepository specialtyRepository, RefreshTokenRepository refreshTokenRepository,
                       PasswordEncoder passwordEncoder, AuthMapper authMapper,
                       JwtAccessTokenIssuer accessTokenIssuer, AuditService auditService,
                       Clock clock) {
        this.userRepository = userRepository;
        this.roleRepository = roleRepository;
        this.userPreferenceRepository = userPreferenceRepository;
        this.doctorRepository = doctorRepository;
        this.specialtyRepository = specialtyRepository;
        this.refreshTokenRepository = refreshTokenRepository;
        this.passwordEncoder = passwordEncoder;
        this.authMapper = authMapper;
        this.accessTokenIssuer = accessTokenIssuer;
        this.auditService = auditService;
        this.clock = clock;
    }

    /** Sprint 2: POST /auth/register - a PATIENT or ELDERLY account, auto-logged in. */
    @Transactional
    public AuthTokensResponse register(RegisterRequest request) {
        String email = normalizeEmail(request.email());
        String nationalId = normalizeDigits(request.nationalId());
        rejectDuplicateIdentity(email, nationalId);

        Role role = roleRepository.findByName(request.role())
                .orElseThrow(() -> new ResourceNotFoundException("این نقش تعریف نشده است"));
        // The mapper persists the e-mail it receives, so the normalized form must be passed on.
        RegisterRequest normalizedRequest = new RegisterRequest(email, request.password(),
                request.fullName(), nationalId, normalizeDigits(request.phone()), request.role(),
                request.birthDate());
        AuthMapper.NewAccount account = authMapper.toNewUser(normalizedRequest, role,
                passwordEncoder.encode(request.password()), nationalId,
                normalizeDigits(request.phone()));
        User user = userRepository.save(account.user());
        userPreferenceRepository.save(account.preference());

        Instant now = clock.instant();
        auditService.recordActor(user.getId());
        return issueTokens(user, now);
    }

    /** Sprint 3: POST /auth/doctor/register - the profile starts PENDING (ERD D31). */
    @Transactional
    public AuthTokensResponse registerDoctor(DoctorRegisterRequest request) {
        String email = normalizeEmail(request.email());
        String nationalId = normalizeDigits(request.nationalId());
        rejectDuplicateIdentity(email, nationalId);
        if (doctorRepository.existsByLicenseNumber(request.licenseNumber())) {
            throw ConflictException.duplicate("شماره نظام پزشکی قبلاً ثبت شده است");
        }

        Specialty specialty = specialtyRepository.findById(request.specialtyId())
                .orElseThrow(() -> new ResourceNotFoundException("تخصص انتخاب‌شده وجود ندارد"));
        Role role = roleRepository.findByName(RoleName.DOCTOR)
                .orElseThrow(() -> new ResourceNotFoundException("نقش پزشک تعریف نشده است"));

        User user = new User(email, passwordEncoder.encode(request.password()), request.fullName(),
                nationalId, role);
        user.setPhone(normalizeDigits(request.phone()));
        user.setBirthDate(request.birthDate());
        user = userRepository.save(user);
        userPreferenceRepository.save(new UserPreference(user));

        Doctor doctor = authMapper.toNewDoctor(request, user, specialty);
        doctorRepository.save(doctor);

        auditService.recordActor(user.getId());
        return issueTokens(user, clock.instant());
    }

    /** Sprint 2: POST /auth/login - lock-out after five failures (ERD D16). */
    @Transactional
    public AuthTokensResponse login(LoginRequest request) {
        User user = userRepository.findByEmail(normalizeEmail(request.email()))
                .orElseThrow(InvalidCredentialsException::new);
        Instant now = clock.instant();

        if (!user.isActive()) {
            throw new AccountDisabledException();
        }
        if (user.getLockedUntil() != null && user.getLockedUntil().isAfter(now)) {
            throw new AccountLockedException(user.getLockedUntil());
        }
        if (!passwordEncoder.matches(request.password(), user.getPasswordHash())) {
            registerFailedAttempt(user, now);
            throw new InvalidCredentialsException();
        }

        user.setFailedLoginAttempts(0);
        user.setLockedUntil(null);
        user.setLastLoginAt(now);
        userRepository.save(user);
        auditService.recordActor(user.getId());
        return issueTokens(user, now);
    }

    /** Sprint 2: POST /auth/refresh - rotation revokes the presented token (ERD D30). */
    @Transactional
    public AuthTokensResponse refresh(RefreshTokenRequest request) {
        Instant now = clock.instant();
        RefreshToken stored = refreshTokenRepository.findByTokenHash(hash(request.refreshToken()))
                .orElseThrow(() -> new InvalidTokenException("توکن تازه‌سازی معتبر نیست"));
        if (stored.getRevokedAt() != null || !stored.getExpiresAt().isAfter(now)) {
            throw new InvalidTokenException("توکن تازه‌سازی منقضی یا باطل شده است");
        }
        User user = stored.getUser();
        if (!user.isActive()) {
            throw new AccountDisabledException();
        }
        if (user.getLockedUntil() != null && user.getLockedUntil().isAfter(now)) {
            throw new AccountLockedException(user.getLockedUntil());
        }

        stored.setRevokedAt(now);
        refreshTokenRepository.save(stored);
        return issueTokens(user, now);
    }

    /**
     * Sprint 2: POST /auth/logout - revokes the presented refresh token.
     *
     * <p>The body may omit the token. The DTO describes that case as "the current session's token",
     * which the service cannot identify without the request context it is not allowed to read, so
     * omitting it revokes every live refresh token of the account. The access token itself expires
     * after 15 minutes.</p>
     */
    @Transactional
    public void logout(Long userId, LogoutRequest request) {
        Instant now = clock.instant();
        if (request != null && request.refreshToken() != null && !request.refreshToken().isBlank()) {
            RefreshToken token = refreshTokenRepository.findByTokenHash(hash(request.refreshToken()))
                    .filter(candidate -> candidate.getUser().getId().equals(userId))
                    .orElseThrow(() -> new InvalidTokenException(
                            "توکن تازه‌سازی معتبر یا متعلق به این حساب نیست"));
            if (token.getRevokedAt() == null) {
                token.setRevokedAt(now);
                refreshTokenRepository.save(token);
            }
            return;
        }
        refreshTokenRepository.revokeAllActiveByUserId(userId, now);
    }

    /**
     * Fifth consecutive failure locks the account (ERD D16): the counter restarts so that the next
     * five failures lock it again once the lock has expired.
     */
    private void registerFailedAttempt(User user, Instant now) {
        int attempts = user.getFailedLoginAttempts() == null ? 0 : user.getFailedLoginAttempts();
        attempts++;
        if (attempts >= MAX_FAILED_ATTEMPTS) {
            user.setFailedLoginAttempts(0);
            user.setLockedUntil(now.plus(LOCK_DURATION));
            userRepository.save(user);
            throw new AccountLockedException(user.getLockedUntil());
        }
        user.setFailedLoginAttempts(attempts);
        userRepository.save(user);
    }

    private AuthTokensResponse issueTokens(User user, Instant now) {
        String accessToken = accessTokenIssuer.issue(user, now);
        String rawRefreshToken = newRefreshToken();
        RefreshToken stored = new RefreshToken(user, hash(rawRefreshToken), now.plus(REFRESH_TOKEN_TTL));
        refreshTokenRepository.save(stored);
        return authMapper.toTokens(user, accessToken, JwtAccessTokenIssuer.ACCESS_TOKEN_TTL_SECONDS,
                rawRefreshToken);
    }

    private void rejectDuplicateIdentity(String email, String nationalId) {
        if (userRepository.existsByEmail(email)) {
            throw ConflictException.duplicate("این ایمیل قبلاً ثبت شده است");
        }
        if (userRepository.existsByNationalId(nationalId)) {
            throw ConflictException.duplicate("این کد ملی قبلاً ثبت شده است");
        }
    }

    /** E-mail is stored lowercase ({@code uq_users_email}, {@code ck_users_email_lower}). */
    static String normalizeEmail(String email) {
        return email == null ? null : email.trim().toLowerCase(Locale.ROOT);
    }

    /**
     * Converts Persian and Arabic-Indic digits to ASCII before saving; the database CHECK rejects
     * the original characters (ERD D15).
     */
    static String normalizeDigits(String value) {
        if (value == null) {
            return null;
        }
        StringBuilder normalized = new StringBuilder(value.length());
        for (char character : value.toCharArray()) {
            if (character >= '\u06F0' && character <= '\u06F9') {
                normalized.append((char) ('0' + character - '\u06F0'));
            } else if (character >= '\u0660' && character <= '\u0669') {
                normalized.append((char) ('0' + character - '\u0660'));
            } else {
                normalized.append(character);
            }
        }
        return normalized.toString();
    }

    /** Refresh tokens are stored as the SHA-256 hex digest, never in clear (ERD D30). */
    static String hash(String rawToken) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(digest.digest(rawToken.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 is not available in this JVM", exception);
        }
    }

    private static String newRefreshToken() {
        byte[] bytes = new byte[32];
        RANDOM.nextBytes(bytes);
        return BASE64_URL.encodeToString(bytes);
    }
}
