package ir.ArkByte.hamyar.notification.api.dto;

import java.time.Instant;

import com.fasterxml.jackson.annotation.JsonProperty;
import io.swagger.v3.oas.annotations.media.Schema;

import ir.ArkByte.hamyar.notification.domain.NotificationEntityType;
import ir.ArkByte.hamyar.notification.domain.NotificationType;

/** One entry of the user's in-app notification feed (API 3.3.1). */
@Schema(description = "One entry of the user's in-app notification feed.")
public record NotificationResponse(
        @Schema(description = "Notification id.", example = "301", requiredMode = Schema.RequiredMode.REQUIRED)
        Long id,
        @Schema(description = "Kind of event that produced the notification. OTP is e-mail only and never appears in the in-app feed.",
                example = "APPOINTMENT_BOOKED", allowableValues = {"REMINDER_DUE",
                "APPOINTMENT_BOOKED", "APPOINTMENT_RESCHEDULED", "APPOINTMENT_CANCELLED",
                "APPOINTMENT_COMPLETED", "DOCTOR_VERIFIED", "DOCTOR_REJECTED", "TEST",
                "OTP", "TICKET_UPDATED", "APPOINTMENT_PAYMENT_EXPIRED"},
                requiredMode = Schema.RequiredMode.REQUIRED)
        NotificationType type,
        @Schema(description = "Short title shown in the feed.", example = "نوبت شما ثبت شد",
                requiredMode = Schema.RequiredMode.REQUIRED)
        String title,
        @Schema(description = "Body of the notification.",
                example = "نوبت دکتر مریم احمدی برای ۹ آذر ثبت شد.",
                requiredMode = Schema.RequiredMode.REQUIRED)
        String body,
        @Schema(description = "Kind of entity `entityId` points at, or null.", example = "APPOINTMENT",
                allowableValues = {"REMINDER", "APPOINTMENT", "DOCTOR", "TICKET"},
                requiredMode = Schema.RequiredMode.NOT_REQUIRED)
        NotificationEntityType entityType,
        @Schema(description = "Id of the referenced entity, or null.", example = "501",
                requiredMode = Schema.RequiredMode.NOT_REQUIRED)
        Long entityId,
        @Schema(description = "Whether the notification was read.", example = "false",
                requiredMode = Schema.RequiredMode.REQUIRED)
        @JsonProperty("isRead") boolean isRead,
        @Schema(description = "When the notification was created.",
                example = "2026-11-06T09:12:00Z", format = "date-time",
                requiredMode = Schema.RequiredMode.REQUIRED)
        Instant createdAt) {
}
