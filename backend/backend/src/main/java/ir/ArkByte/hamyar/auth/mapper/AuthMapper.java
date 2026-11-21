package ir.ArkByte.hamyar.auth.mapper;

import org.springframework.stereotype.Component;

import ir.ArkByte.hamyar.auth.api.dto.AuthTokensResponse;
import ir.ArkByte.hamyar.auth.api.dto.DoctorRegisterRequest;
import ir.ArkByte.hamyar.auth.api.dto.RegisterRequest;
import ir.ArkByte.hamyar.doctor.domain.Doctor;
import ir.ArkByte.hamyar.doctor.domain.Specialty;
import ir.ArkByte.hamyar.user.domain.Role;
import ir.ArkByte.hamyar.user.domain.User;
import ir.ArkByte.hamyar.user.domain.UserPreference;
import ir.ArkByte.hamyar.user.mapper.UserMapper;

/**
 * Stateless creation mappings for registration and authentication.
 *
 * <p>The mapper receives already prepared values: the hashed password and the normalised
 * national ID and phone. It never hashes, normalises or generates tokens itself.
 *
 * <p>Requires fetched: {@code user.role} for the token response.
 */
@Component
public class AuthMapper {

    /** Token type of every auth response (API 2.1.1). */
    public static final String TOKEN_TYPE = "Bearer";

    private final UserMapper userMapper;

    public AuthMapper(UserMapper userMapper) {
        this.userMapper = userMapper;
    }

    /**
     * A new account together with its default preferences row. The service persists both in one
     * transaction, which is why the pair is returned instead of a bare {@link User}.
     */
    public record NewAccount(User user, UserPreference preference) {
    }

    /**
     * Builds a self-service account with its default preferences.
     *
     * @param role                  the PATIENT or ELDERLY role row, resolved by the service
     * @param passwordHash          the already hashed password
     * @param normalizedNationalId  the ASCII national ID after digit normalisation (ERD D15)
     * @param normalizedPhone       the ASCII phone number, or null
     */
    public NewAccount toNewUser(RegisterRequest request, Role role, String passwordHash,
                                String normalizedNationalId, String normalizedPhone) {
        User user = new User(request.email(), passwordHash, request.fullName(),
                normalizedNationalId, role);
        user.setPhone(normalizedPhone);
        user.setBirthDate(request.birthDate());
        return new NewAccount(user, new UserPreference(user));
    }

    /**
     * Builds the doctor profile of a new DOCTOR account with verificationStatus PENDING.
     *
     * @param user      the persisted account
     * @param specialty the existing specialty row, resolved by the service
     */
    public Doctor toNewDoctor(DoctorRegisterRequest request, User user, Specialty specialty) {
        Doctor doctor = new Doctor(user, specialty, request.licenseNumber());
        doctor.setBio(request.bio());
        doctor.setClinicAddress(request.clinicAddress());
        doctor.setLatitude(request.latitude());
        doctor.setLongitude(request.longitude());
        return doctor;
    }

    /** Wraps an issued token pair with the basic profile. */
    public AuthTokensResponse toTokens(User user, String accessToken, int expiresIn,
                                       String refreshToken) {
        return new AuthTokensResponse(
                userMapper.toSummary(user),
                accessToken,
                TOKEN_TYPE,
                expiresIn,
                refreshToken);
    }
}
