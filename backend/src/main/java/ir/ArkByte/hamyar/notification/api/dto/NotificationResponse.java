package ir.ArkByte.hamyar.notification.api.dto;

import java.time.Instant;

import com.fasterxml.jackson.annotation.JsonProperty;

import ir.ArkByte.hamyar.notification.domain.NotificationEntityType;
import ir.ArkByte.hamyar.notification.domain.NotificationType;

/** One entry of the user's in-app notification feed (API 3.3.1). */
public record NotificationResponse(
        Long id,
        NotificationType type,
        String title,
        String body,
        NotificationEntityType entityType,
        Long entityId,
        @JsonProperty("isRead") boolean isRead,
        Instant createdAt) {
}
