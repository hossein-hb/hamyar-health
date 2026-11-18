package ir.ArkByte.hamyar.user.mapper;

import java.util.List;

import org.springframework.stereotype.Component;

import ir.ArkByte.hamyar.appointment.api.dto.AppointmentSummaryResponse;
import ir.ArkByte.hamyar.appointment.api.dto.BookingProposalResponse;
import ir.ArkByte.hamyar.assessment.api.dto.AssessmentResponse;
import ir.ArkByte.hamyar.notification.api.dto.FamilyContactResponse;
import ir.ArkByte.hamyar.notification.api.dto.NotificationResponse;
import ir.ArkByte.hamyar.reminder.api.dto.ReminderResponse;
import ir.ArkByte.hamyar.user.api.dto.UpdatePreferencesRequest;
import ir.ArkByte.hamyar.user.api.dto.UpdateProfileRequest;
import ir.ArkByte.hamyar.user.api.dto.UserPreferencesResponse;
import ir.ArkByte.hamyar.user.api.dto.UserDataExportResponse;
import ir.ArkByte.hamyar.user.api.dto.UserProfileResponse;
import ir.ArkByte.hamyar.user.api.dto.UserSummaryResponse;
import ir.ArkByte.hamyar.user.domain.User;
import ir.ArkByte.hamyar.user.domain.UserPreference;

/**
 * Stateless mappings of {@link User} and {@link UserPreference}.
 *
 * <p>Requires fetched: {@code user.role}. The national ID, password hash and lock counters are
 * never mapped (ERD D15, D16).
 */
@Component
public class UserMapper {

    /** Compact projection used in the auth token response. */
    public UserSummaryResponse toSummary(User user) {
        return new UserSummaryResponse(
                user.getId(),
                user.getRole().getName(),
                user.getFullName(),
                user.getEmail());
    }

    /** Own profile projection; the national ID is intentionally absent. */
    public UserProfileResponse toProfile(User user) {
        return new UserProfileResponse(
                user.getId(),
                user.getRole().getName(),
                user.getEmail(),
                user.getFullName(),
                user.getPhone(),
                user.getBirthDate(),
                user.getCreatedAt());
    }

    /** UI preferences of the user. */
    public UserPreferencesResponse toPreferences(UserPreference preference) {
        return new UserPreferencesResponse(
                preference.getFontSize(),
                preference.isSimpleMode(),
                preference.isVoiceEnabled(),
                preference.isHighContrast());
    }

    /** Applies a whole-object preferences update. */
    public void applyPreferences(UserPreference preference, UpdatePreferencesRequest request) {
        preference.setFontSize(request.fontSize());
        preference.setSimpleMode(Boolean.TRUE.equals(request.simpleMode()));
        preference.setVoiceEnabled(Boolean.TRUE.equals(request.voiceEnabled()));
        preference.setHighContrast(Boolean.TRUE.equals(request.highContrast()));
    }

    /**
     * Assembles the privacy export from already mapped parts (API 4.3.1). The service supplies the
     * lists in the order the user owns them; the mapper only groups them.
     */
    public UserDataExportResponse toDataExport(UserProfileResponse profile,
                                               UserPreferencesResponse preferences,
                                               List<ReminderResponse> reminders,
                                               List<FamilyContactResponse> contacts,
                                               List<AppointmentSummaryResponse> appointments,
                                               List<AssessmentResponse> assessments,
                                               List<BookingProposalResponse> proposals,
                                               List<NotificationResponse> notifications) {
        return new UserDataExportResponse(profile, preferences, reminders, contacts, appointments,
                assessments, proposals, notifications);
    }

    /** Applies the editable profile fields; email and role stay immutable. */
    public void applyProfile(User user, UpdateProfileRequest request) {
        user.setFullName(request.fullName());
        user.setPhone(request.phone());
        user.setBirthDate(request.birthDate());
    }
}
