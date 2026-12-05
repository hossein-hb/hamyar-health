package ir.ArkByte.hamyar.notification.mapper;

import org.springframework.stereotype.Component;

import ir.ArkByte.hamyar.notification.api.dto.NotificationResponse;
import ir.ArkByte.hamyar.notification.domain.Notification;

/**
 * Stateless mapping of the in-app notification feed.
 *
 * <p>Requires fetched: nothing beyond the notification itself; the recipient is not exposed in the
 * response.</p>
 */
@Component
public class NotificationMapper {

    /** One entry of the in-app feed. */
    public NotificationResponse toResponse(Notification notification) {
        return new NotificationResponse(
                notification.getId(),
                notification.getNotificationType(),
                notification.getTitle(),
                notification.getBody(),
                notification.getEntityType(),
                notification.getEntityId(),
                notification.isRead(),
                notification.getCreatedAt());
    }
}
