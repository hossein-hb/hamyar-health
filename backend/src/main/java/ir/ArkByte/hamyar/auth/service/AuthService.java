package ir.ArkByte.hamyar.auth.service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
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
import ir.ArkByte.hamyar.auth.api.dto.MessageResponse;
import ir.ArkByte.hamyar.auth.api.dto.OtpTokenResponse;
import ir.ArkByte.hamyar.auth.api.dto.RefreshTokenRequest;
import ir.ArkByte.hamyar.auth.api.dto.RegisterRequest;
import ir.ArkByte.hamyar.auth.api.dto.ResetPasswordRequest;
import ir.ArkByte.hamyar.auth.api.dto.SendOtpRequest;
import ir.ArkByte.hamyar.auth.api.dto.VerifyOtpRequest;
import ir.ArkByte.hamyar.auth.mapper.AuthMapper;
import ir.ArkByte.hamyar.auth.otp.OtpScope;
import ir.ArkByte.hamyar.auth.otp.OtpService;
import ir.ArkByte.hamyar.common.exception.AccountDisabledException;
import ir.ArkByte.hamyar.common.exception.AccountLockedException;
import ir.ArkByte.hamyar.common.exception.ConflictException;
import ir.ArkByte.hamyar.common.exception.InvalidCredentialsException;
import ir.ArkByte.hamyar.common.exception.InvalidTokenException;
import ir.ArkByte.hamyar.common.exception.ResourceNotFoundException;
import ir.ArkByte.hamyar.doctor.domain.Doctor;
import ir.ArkByte.hamyar.doctor.domain.DoctorVerificationStatus;
import ir.ArkByte.hamyar.doctor.domain.Specialty;
import ir.ArkByte.hamyar.doctor.repository.DoctorRepository;
import ir.ArkByte.hamyar.doctor.repository.SpecialtyRepository;
import ir.ArkByte.hamyar.location.service.AddressService;
import ir.ArkByte.hamyar.payment.domain.DoctorFinancialAccount;
import ir.ArkByte.hamyar.payment.repository.DoctorFinancialAccountRepository;
import ir.ArkByte.hamyar.wallet.domain.Wallet;
import ir.ArkByte.hamyar.wallet.repository.WalletRepository;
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
 * <p>Registration and the password reset are three-step flows, mirrored from the auth service of the
 * project: the e-mail receives a short-lived code kept in Redis, the matching code is exchanged for
 * a short-lived token, and that token unlocks the step that finally writes the account (or the new
 * password). A patient is signed in at the end of the flow; a doctor is not, because the profile
 * waits for the admin's verification (ERD D31).</p>
 *
 * <p>Security rules implemented here come from ERD D15, D16 and D30: passwords are BCrypt hashes,
 * the national id is normalised to ASCII and never returned, five consecutive failures lock the
 * account for 15 minutes, and only the SHA-256 hash of a refresh token is stored so logout and
 * rotation can revoke it server-side. Access tokens are additionally registered in Redis, so they
 * can be revoked before their 15-minute lifetime ends.</p>
 */
@Service
public class AuthService {

    /** Failed logins before the account is locked (ERD D16). */
    static final int MAX_FAILED_ATTEMPTS = 5;
    /** Lock duration after the fifth failure (ERD D16). */
    static final Duration LOCK_DURATION = Duration.ofMinutes(15);

    /**
     * How long after a rotation the same refresh token may be presented again without being read as
     * theft. It covers the harmless loser of two concurrent rotations of one browser session (two
     * tabs restoring the session at the same time, a double submit), which must not end the freshly
     * issued session of the other tab.
     */
    static final Duration ROTATION_GRACE = Duration.ofSeconds(30);

    private final UserRepository userRepository;
    private final RoleRepository roleRepository;
    private final UserPreferenceRepository userPreferenceRepository;
    private final DoctorRepository doctorRepository;
    private final SpecialtyRepository specialtyRepository;
    private final DoctorFinancialAccountRepository doctorFinancialAccountRepository;
    private final WalletRepository walletRepository;
    private final RefreshTokenRepository refreshTokenRepository;
    private final PasswordEncoder passwordEncoder;
    private final AuthMapper authMapper;
    private final JwtAccessTokenIssuer accessTokenIssuer;
    private final JwtRefreshTokenIssuer refreshTokenIssuer;
    private final AccessTokenStore accessTokenStore;
    private final RefreshTokenRevoker sessionRevoker;
    private final OtpService otpService;
    private final AuditService auditService;
    private final AddressService addressService;
    private final Clock clock;

    public AuthService(UserRepository userRepository, RoleRepository roleRepository,
                       UserPreferenceRepository userPreferenceRepository, DoctorRepository doctorRepository,
                       SpecialtyRepository specialtyRepository,
                       DoctorFinancialAccountRepository doctorFinancialAccountRepository,
                       WalletRepository walletRepository, RefreshTokenRepository refreshTokenRepository,
                       PasswordEncoder passwordEncoder, AuthMapper authMapper,
                       JwtAccessTokenIssuer accessTokenIssuer,
                       JwtRefreshTokenIssuer refreshTokenIssuer, AccessTokenStore accessTokenStore,
                       RefreshTokenRevoker sessionRevoker,
                       OtpService otpService, AuditService auditService,
                       AddressService addressService, Clock clock) {
        this.userRepository = userRepository;
        this.roleRepository = roleRepository;
        this.userPreferenceRepository = userPreferenceRepository;
        this.doctorRepository = doctorRepository;
        this.specialtyRepository = specialtyRepository;
        this.doctorFinancialAccountRepository = doctorFinancialAccountRepository;
        this.walletRepository = walletRepository;
        this.refreshTokenRepository = refreshTokenRepository;
        this.passwordEncoder = passwordEncoder;
        this.authMapper = authMapper;
        this.accessTokenIssuer = accessTokenIssuer;
        this.refreshTokenIssuer = refreshTokenIssuer;
        this.accessTokenStore = accessTokenStore;
        this.sessionRevoker = sessionRevoker;
        this.otpService = otpService;
        this.auditService = auditService;
        this.addressService = addressService;
        this.clock = clock;
    }

    /**
     * First step of registration: mails a code to an address that is not registered yet and returns
     * the short-lived token of this request.
     */
    public OtpTokenResponse sendRegistrationCode(SendOtpRequest request) {
        String email = normalizeEmail(request.email());
        if (userRepository.existsByEmail(email)) {
            throw ConflictException.duplicate("این ایمیل قبلاً ثبت شده است");
        }
        return otpService.sendCode(email, OtpScope.REGISTRATION);
    }

    /**
     * Second step of registration: a matching code is exchanged for the token that unlocks the
     * account form.
     */
    public OtpTokenResponse verifyRegistrationCode(VerifyOtpRequest request) {
        String email = normalizeEmail(request.email());
        String token = otpService.verifyCode(email, request.code(), request.requestToken(),
                OtpScope.REGISTRATION);
        return new OtpTokenResponse(token, "کد تایید شد؛ اطلاعات حساب را تکمیل کنید");
    }

    /**
     * Third step of registration: a PATIENT account, auto-logged in. The e-mail must
     * carry the token of the verified code; the token is consumed once the account is written.
     */
    @Transactional
    public AuthTokensResponse register(RegisterRequest request) {
        String email = normalizeEmail(request.email());
        otpService.requireToken(email, request.signupToken(), OtpScope.REGISTRATION);

        String nationalId = normalizeDigits(request.nationalId());
        rejectDuplicateIdentity(email, nationalId);

        Role role = roleRepository.findByName(request.role())
                .orElseThrow(() -> new ResourceNotFoundException("این نقش تعریف نشده است"));
        // The mapper persists the e-mail it receives, so the normalized form must be passed on.
        RegisterRequest normalizedRequest = new RegisterRequest(email, request.password(),
                request.fullName(), nationalId, normalizeDigits(request.phone()), request.role(),
                request.birthDate(), request.signupToken());
        AuthMapper.NewAccount account = authMapper.toNewUser(normalizedRequest, role,
                passwordEncoder.encode(request.password()), nationalId,
                normalizeDigits(request.phone()));
        account.user().setPasswordChangedAt(clock.instant());
        User user = userRepository.save(account.user());
        userPreferenceRepository.save(account.preference());
        if (role.getName() == RoleName.PATIENT) {
            walletRepository.save(new Wallet(user));
        }

        Instant now = clock.instant();
        auditService.recordActor(user.getId());
        otpService.consumeToken(email, request.signupToken(), OtpScope.REGISTRATION);
        return issueTokens(user, now);
    }

    /**
     * Third step of registration of a doctor: the profile starts PENDING (ERD D31) and no session is
     * issued - the response only says that the admin must approve the account first.
     */
    @Transactional
    public MessageResponse registerDoctor(DoctorRegisterRequest request) {
        String email = normalizeEmail(request.email());
        otpService.requireToken(email, request.signupToken(), OtpScope.REGISTRATION);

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
        user.setPasswordChangedAt(clock.instant());
        user = userRepository.save(user);
        userPreferenceRepository.save(new UserPreference(user));

        Doctor doctor = authMapper.toNewDoctor(request, user, specialty);
        addressService.apply(doctor, request.address());
        addressService.syncCoordinates(doctor);
        doctorRepository.save(doctor);
        doctorFinancialAccountRepository.save(new DoctorFinancialAccount(doctor));

        auditService.recordActor(user.getId());
        otpService.consumeToken(email, request.signupToken(), OtpScope.REGISTRATION);

        return new MessageResponse(
                "اطلاعات شما ثبت شد؛ حساب پزشکی شما پس از تایید مدیر فعال و در جست‌وجو نمایش داده می‌شود.");
    }

    /** First step of the password reset: mails a code to a registered address. */
    public OtpTokenResponse sendPasswordResetCode(SendOtpRequest request) {
        String email = normalizeEmail(request.email());
        if (!userRepository.existsByEmail(email)) {
            throw new ResourceNotFoundException("کاربری با این ایمیل یافت نشد");
        }
        return otpService.sendCode(email, OtpScope.PASSWORD_RESET);
    }

    /** Second step of the password reset: a matching code is exchanged for the reset token. */
    public OtpTokenResponse verifyPasswordResetCode(VerifyOtpRequest request) {
        String email = normalizeEmail(request.email());
        String token = otpService.verifyCode(email, request.code(), request.requestToken(),
                OtpScope.PASSWORD_RESET);
        return new OtpTokenResponse(token, "کد تایید شد؛ رمز عبور جدید را وارد کنید");
    }

    /**
     * Last step of the password reset: stores the new hash, clears the lock-out counters, revokes
     * every refresh token (database) and every access token (Redis) of the account.
     */
    @Transactional
    public MessageResponse resetPassword(ResetPasswordRequest request) {
        String email = normalizeEmail(request.email());
        otpService.requireToken(email, request.token(), OtpScope.PASSWORD_RESET);

        User user = userRepository.findByEmail(email)
                .orElseThrow(() -> new ResourceNotFoundException("کاربری با این ایمیل یافت نشد"));

        Instant now = clock.instant();
        user.setPasswordHash(passwordEncoder.encode(request.newPassword()));
        user.setPasswordChangedAt(now);
        user.setFailedLoginAttempts(0);
        user.setLockedUntil(null);
        userRepository.save(user);

        auditService.recordActor(user.getId());
        refreshTokenRepository.revokeAllActiveByUserId(user.getId(), now);
        accessTokenStore.revokeAllForUser(user.getId());
        otpService.consumeToken(email, request.token(), OtpScope.PASSWORD_RESET);

        return new MessageResponse("رمز عبور با موفقیت تغییر کرد");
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
        // A doctor profile is only usable once an admin verified it (ERD D31). The check runs after
        // the password, so it never tells a stranger that this address is a doctor.
        if (user.getRole().getName() == RoleName.DOCTOR && !isVerifiedDoctor(user)) {
            throw new AccountDisabledException(
                    "حساب پزشکی شما هنوز تایید نشده است؛ پس از تایید مدیر می‌توانید وارد شوید");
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
        // The presented value must be a signed, unexpired refresh JWT of this issuer and audience
        // first; the database row of its hash then says whether that exact token was revoked or
        // already rotated. Signature validation alone must never mint a new session, because the
        // database is what makes rotation and logout effective.
        JwtRefreshTokenIssuer.RefreshClaims claims = refreshTokenIssuer
                .verify(request.refreshToken(), now)
                .orElseThrow(() -> new InvalidTokenException("توکن تازه‌سازی معتبر نیست"));
        // The row is locked until this transaction ends, so a second refresh with the same token
        // waits here and then sees it revoked instead of rotating it a second time.
        RefreshToken stored = refreshTokenRepository.findByTokenHash(hash(request.refreshToken()))
                .orElseThrow(() -> new InvalidTokenException("توکن تازه‌سازی معتبر نیست"));
        if (!stored.getExpiresAt().isAfter(now)) {
            throw new InvalidTokenException("توکن تازه‌سازی منقضی یا باطل شده است");
        }
        if (stored.getRevokedAt() != null) {
            rejectReplayedToken(stored, now);
            throw new InvalidTokenException("توکن تازه‌سازی منقضی یا باطل شده است");
        }
        User user = stored.getUser();
        if (!user.getId().equals(claims.userId())) {
            throw new InvalidTokenException("توکن تازه‌سازی معتبر نیست");
        }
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
        * Sprint 2: POST /auth/logout - revokes the presented access token and refresh session.
     *
        * <p>With a refresh token, only that refresh token and the authenticated access token are
        * revoked. Without one, all access and refresh tokens of the account are revoked.</p>
     */
    @Transactional
    public void logout(Long userId, LogoutRequest request, String accessToken) {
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
            accessTokenStore.revokeForUser(userId, accessToken);
            return;
        }
        refreshTokenRepository.revokeAllActiveByUserId(userId, now);
        accessTokenStore.revokeAllForUser(userId);
    }

    /**
     * A refresh token that was already rotated or revoked, presented a second time.
     *
     * <p>Inside {@link #ROTATION_GRACE} this is the harmless loser of two concurrent rotations of one
     * browser session, so the request is simply refused and the pair the winner received stays
     * valid. Older than that, no legitimate client can still hold the token: the replay is the
     * signature of a stolen token, and every session of the account is ended so the thief and the
     * victim both have to sign in again (ERD D30).</p>
     */
    private void rejectReplayedToken(RefreshToken token, Instant now) {
        if (token.getRevokedAt().isBefore(now.minus(ROTATION_GRACE))) {
            sessionRevoker.revokeEverySession(token.getUser().getId(), now);
        }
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

    /** A doctor may sign in only while the admin keeps the profile verified. */
    private boolean isVerifiedDoctor(User user) {
        return doctorRepository.findByUserId(user.getId())
                .map(doctor -> doctor.getVerificationStatus() == DoctorVerificationStatus.VERIFIED)
                .orElse(false);
    }

    /**
     * Mints one access/refresh pair: the access token is registered in Redis so it stays revocable
     * for its whole lifetime, and only the hash of the refresh token reaches the database.
     */
    private AuthTokensResponse issueTokens(User user, Instant now) {
        String accessToken = accessTokenIssuer.issue(user, now);
        accessTokenStore.store(accessToken, user.getId(), accessTokenIssuer.ttl());
        String rawRefreshToken = refreshTokenIssuer.issue(user, now);
        RefreshToken stored = new RefreshToken(user, hash(rawRefreshToken),
                now.plus(refreshTokenIssuer.ttl()));
        refreshTokenRepository.save(stored);
        return authMapper.toTokens(user, accessToken, accessTokenIssuer.ttlSeconds(),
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

}
