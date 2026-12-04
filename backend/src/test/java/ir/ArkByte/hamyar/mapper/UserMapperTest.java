package ir.ArkByte.hamyar.mapper;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.time.LocalDate;
import java.util.List;

import org.junit.jupiter.api.Test;

import ir.ArkByte.hamyar.support.TestFixtures;
import ir.ArkByte.hamyar.user.api.dto.UpdateProfileRequest;
import ir.ArkByte.hamyar.user.api.dto.UserPreferencesResponse;
import ir.ArkByte.hamyar.user.api.dto.UserProfileResponse;
import ir.ArkByte.hamyar.user.api.dto.UserSummaryResponse;
import ir.ArkByte.hamyar.user.domain.FontSize;
import ir.ArkByte.hamyar.user.domain.RoleName;
import ir.ArkByte.hamyar.user.domain.User;
import ir.ArkByte.hamyar.user.domain.UserPreference;
import ir.ArkByte.hamyar.user.mapper.UserMapper;

class UserMapperTest {

    private final UserMapper mapper = new UserMapper();

    @Test
    void summaryIsFullyPopulated() {
        User user = TestFixtures.user(42L, RoleName.PATIENT);

        UserSummaryResponse response = mapper.toSummary(user);

        assertNotNull(response.id());
        assertNotNull(response.role());
        assertNotNull(response.fullName());
        assertNotNull(response.email());
        assertEquals(RoleName.PATIENT, response.role());
        TestFixtures.assertNoForbiddenComponents(response);
    }

    @Test
    void profileIsFullyPopulatedAndHidesTheNationalId() {
        User user = TestFixtures.user(42L, RoleName.PATIENT);

        UserProfileResponse response = mapper.toProfile(user);

        assertNotNull(response.id());
        assertNotNull(response.role());
        assertNotNull(response.email());
        assertNotNull(response.fullName());
        assertNotNull(response.phone());
        assertNotNull(response.birthDate());
        assertNotNull(response.createdAt());
        TestFixtures.assertNoForbiddenComponents(response);
    }

    @Test
    void preferencesMapBothWays() {
        UserPreference preference = TestFixtures.preferences(TestFixtures.user(1L, RoleName.PATIENT));

        UserPreferencesResponse response = mapper.toPreferences(preference);

        assertEquals(FontSize.LARGE, response.fontSize());
        assertEquals(true, response.simpleMode());
        assertEquals(true, response.voiceEnabled());
        assertEquals(true, response.highContrast());
        assertEquals(120, response.reminderLeadTimeMinutes());
        TestFixtures.assertNoForbiddenComponents(response);
    }

    @Test
    void applyPreferencesReplacesEveryField() {
        UserPreference preference = TestFixtures.preferences(TestFixtures.user(1L, RoleName.PATIENT));

        mapper.applyPreferences(preference, new ir.ArkByte.hamyar.user.api.dto.UpdatePreferencesRequest(
                FontSize.SMALL, false, false, false, 30));

        assertEquals(FontSize.SMALL, preference.getFontSize());
        assertEquals(false, preference.isSimpleMode());
        assertEquals(false, preference.isVoiceEnabled());
        assertEquals(false, preference.isHighContrast());
        assertEquals(30, preference.getReminderLeadTimeMinutes());
    }

    @Test
    void applyProfileChangesOnlyTheEditableFields() {
        User user = TestFixtures.user(42L, RoleName.PATIENT);
        String originalEmail = user.getEmail();
        RoleName originalRole = user.getRole().getName();

        mapper.applyProfile(user, new UpdateProfileRequest("نام تازه", "09129999999",
                LocalDate.of(1960, 2, 2)));

        assertEquals("نام تازه", user.getFullName());
        assertEquals("09129999999", user.getPhone());
        assertEquals(LocalDate.of(1960, 2, 2), user.getBirthDate());
        assertEquals(originalEmail, user.getEmail());
        assertEquals(originalRole, user.getRole().getName());
        assertNotNull(user.getNationalId());
    }

    @Test
    void nullableProfileFieldsStayNull() {
        User user = TestFixtures.user(7L, RoleName.PATIENT);
        user.setPhone(null);
        user.setBirthDate(null);

        UserProfileResponse response = mapper.toProfile(user);

        assertNull(response.phone());
        assertNull(response.birthDate());
    }

    @Test
    void dataExportGroupsAlreadyMappedParts() {
        User user = TestFixtures.user(42L, RoleName.PATIENT);
        UserProfileResponse profile = mapper.toProfile(user);
        UserPreferencesResponse preferences = mapper.toPreferences(TestFixtures.preferences(user));

        var export = mapper.toDataExport(profile, preferences, List.of(), List.of(), List.of(),
                List.of(), List.of());

        assertNotNull(export.profile());
        assertNotNull(export.preferences());
        assertEquals(0, export.reminders().size());
        TestFixtures.assertNoForbiddenComponents(export);
    }

    @Test
    void mapperHoldsNoPersistenceInfrastructure() {
        TestFixtures.assertNoPersistenceFields(UserMapper.class);
    }
}
