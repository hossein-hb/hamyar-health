package ir.ArkByte.hamyar.user.api.dto;

import java.util.List;

import io.swagger.v3.oas.annotations.media.Schema;
import ir.ArkByte.hamyar.appointment.api.dto.AppointmentSummaryResponse;
import ir.ArkByte.hamyar.appointment.api.dto.BookingProposalResponse;
import ir.ArkByte.hamyar.assessment.api.dto.AssessmentResponse;
import ir.ArkByte.hamyar.notification.api.dto.NotificationResponse;
import ir.ArkByte.hamyar.reminder.api.dto.ReminderResponse;

/** Response of GET /users/me/data-export (API 4.3.1, NFR-02). */
@Schema(description = "Privacy export of everything the signed-in user owns (NFR-02). No token and "
        + "no national id is part of it.")
public record UserDataExportResponse(
        @Schema(description = "The profile.", requiredMode = Schema.RequiredMode.REQUIRED)
        UserProfileResponse profile,
        @Schema(description = "The preferences.", requiredMode = Schema.RequiredMode.REQUIRED)
        UserPreferencesResponse preferences,
        @Schema(description = "Every reminder of the user.", requiredMode = Schema.RequiredMode.REQUIRED)
        List<ReminderResponse> reminders,
        @Schema(description = "Every appointment the user is a party of.",
                requiredMode = Schema.RequiredMode.REQUIRED)
        List<AppointmentSummaryResponse> appointments,
        @Schema(description = "Every assessment of the user.", requiredMode = Schema.RequiredMode.REQUIRED)
        List<AssessmentResponse> assessments,
        @Schema(description = "Every booking proposal of the user.",
                requiredMode = Schema.RequiredMode.REQUIRED)
        List<BookingProposalResponse> proposals,
        @Schema(description = "Every in-app notification of the user.",
                requiredMode = Schema.RequiredMode.REQUIRED)
        List<NotificationResponse> notifications) {
}
