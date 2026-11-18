package ir.ArkByte.hamyar.user.api.dto;

import java.util.List;

import ir.ArkByte.hamyar.appointment.api.dto.AppointmentSummaryResponse;
import ir.ArkByte.hamyar.appointment.api.dto.BookingProposalResponse;
import ir.ArkByte.hamyar.assessment.api.dto.AssessmentResponse;
import ir.ArkByte.hamyar.notification.api.dto.FamilyContactResponse;
import ir.ArkByte.hamyar.notification.api.dto.NotificationResponse;
import ir.ArkByte.hamyar.reminder.api.dto.ReminderResponse;

/** Response of GET /users/me/data-export (API 4.3.1, NFR-02). */
public record UserDataExportResponse(
        UserProfileResponse profile,
        UserPreferencesResponse preferences,
        List<ReminderResponse> reminders,
        List<FamilyContactResponse> contacts,
        List<AppointmentSummaryResponse> appointments,
        List<AssessmentResponse> assessments,
        List<BookingProposalResponse> proposals,
        List<NotificationResponse> notifications) {
}
