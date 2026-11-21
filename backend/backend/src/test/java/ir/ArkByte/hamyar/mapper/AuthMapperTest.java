package ir.ArkByte.hamyar.mapper;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.time.LocalDate;

import org.junit.jupiter.api.Test;

import ir.ArkByte.hamyar.auth.api.dto.AuthTokensResponse;
import ir.ArkByte.hamyar.auth.api.dto.DoctorRegisterRequest;
import ir.ArkByte.hamyar.auth.api.dto.RegisterRequest;
import ir.ArkByte.hamyar.auth.mapper.AuthMapper;
import ir.ArkByte.hamyar.doctor.domain.Doctor;
import ir.ArkByte.hamyar.doctor.domain.DoctorVerificationStatus;
import ir.ArkByte.hamyar.doctor.domain.Specialty;
import ir.ArkByte.hamyar.support.TestFixtures;
import ir.ArkByte.hamyar.user.domain.FontSize;
import ir.ArkByte.hamyar.user.domain.Role;
import ir.ArkByte.hamyar.user.domain.RoleName;
import ir.ArkByte.hamyar.user.domain.User;
import ir.ArkByte.hamyar.user.mapper.UserMapper;

class AuthMapperTest {

    private final AuthMapper mapper = new AuthMapper(new UserMapper());

    @Test
    void newUserFillsEveryMandatoryEntityFieldAndBuildsDefaultPreferences() {
        RegisterRequest request = new RegisterRequest("ali@example.com", "Secret1234", "علی رضایی",
                "0012345678", "09121234567", RoleName.ELDERLY, LocalDate.of(1955, 3, 12),
                "signup-token");
        Role role = TestFixtures.role(RoleName.ELDERLY);

        AuthMapper.NewAccount account = mapper.toNewUser(request, role, "$2a$10$hash",
                "0012345678", "09121234567");

        User user = account.user();
        assertEquals("ali@example.com", user.getEmail());
        assertEquals("$2a$10$hash", user.getPasswordHash());
        assertEquals("علی رضایی", user.getFullName());
        assertEquals("0012345678", user.getNationalId());
        assertSame(role, user.getRole());
        assertEquals("09121234567", user.getPhone());
        assertEquals(LocalDate.of(1955, 3, 12), user.getBirthDate());

        assertSame(user, account.preference().getUser());
        assertEquals(FontSize.MEDIUM, account.preference().getFontSize());
        assertFalse(account.preference().isSimpleMode());
        assertTrue(account.preference().isVoiceEnabled());
        assertFalse(account.preference().isHighContrast());
    }

    @Test
    void newDoctorFillsProfileAndStartsPending() {
        User user = TestFixtures.user(12L, RoleName.DOCTOR);
        Specialty specialty = TestFixtures.specialty(4, "قلب و عروق");
        DoctorRegisterRequest request = new DoctorRegisterRequest("doctor@example.com", "Secret1234",
                "دکتر مریم احمدی", "0012345678", "09121234567", LocalDate.of(1980, 5, 5), 4,
                "LIC-123", "bio", "Tehran", new BigDecimal("35.700000"),
                new BigDecimal("51.400000"), null, "signup-token");

        Doctor doctor = mapper.toNewDoctor(request, user, specialty);

        assertSame(user, doctor.getUser());
        assertSame(specialty, doctor.getSpecialty());
        assertEquals("LIC-123", doctor.getLicenseNumber());
        assertEquals("bio", doctor.getBio());
        assertEquals("Tehran", doctor.getClinicAddress());
        assertEquals(new BigDecimal("35.700000"), doctor.getLatitude());
        assertEquals(new BigDecimal("51.400000"), doctor.getLongitude());
        assertEquals(DoctorVerificationStatus.PENDING, doctor.getVerificationStatus());
        assertTrue(doctor.isAcceptingBookings());
    }

    @Test
    void tokensCarryTheUserSummaryAndBearerType() {
        User user = TestFixtures.user(42L, RoleName.PATIENT);

        AuthTokensResponse response = mapper.toTokens(user, "access", 900, "refresh");

        assertNotNull(response.user());
        assertEquals(42L, response.user().id());
        assertEquals("access", response.accessToken());
        assertEquals("Bearer", response.tokenType());
        assertEquals(900, response.expiresIn());
        assertEquals("refresh", response.refreshToken());
        TestFixtures.assertNoForbiddenComponents(response);
    }

    @Test
    void mapperHoldsNoPersistenceInfrastructure() {
        TestFixtures.assertNoPersistenceFields(AuthMapper.class);
    }
}
