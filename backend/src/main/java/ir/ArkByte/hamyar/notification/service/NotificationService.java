package ir.ArkByte.hamyar.notification.service;

import java.util.List;

import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import ir.ArkByte.hamyar.common.exception.ResourceNotFoundException;
import ir.ArkByte.hamyar.common.mapper.PageMapper;
import ir.ArkByte.hamyar.common.web.PageResponse;
import ir.ArkByte.hamyar.notification.api.dto.NotificationResponse;
import ir.ArkByte.hamyar.notification.domain.Notification;
import ir.ArkByte.hamyar.notification.domain.NotificationEntityType;
import ir.ArkByte.hamyar.notification.domain.NotificationType;
import ir.ArkByte.hamyar.notification.mapper.NotificationMapper;
import ir.ArkByte.hamyar.notification.repository.NotificationRepository;
import ir.ArkByte.hamyar.user.domain.User;
import ir.ArkByte.hamyar.user.repository.UserRepository;

/**
 * The user's in-app notification feed (Sprint 3: 3.3.1-3.3.3) and the single place other services
 * publish events into it (booking, reschedule, cancellation, completion, doctor verification,
 * family test messages).
 *
 * <p>The feed is the MVP's only user-facing channel (ERD D29); family e-mail/SMS delivery is a
 * simulated event recorded in {@code notification_deliveries} and is out of the request path.</p>
 */
@Service
@Transactional(readOnly = true)
public class NotificationService {

    private final NotificationRepository notificationRepository;
    private final UserRepository userRepository;
    private final NotificationMapper notificationMapper;

    public NotificationService(NotificationRepository notificationRepository,
                               UserRepository userRepository, NotificationMapper notificationMapper) {
        this.notificationRepository = notificationRepository;
        this.userRepository = userRepository;
        this.notificationMapper = notificationMapper;
    }

    /** Sprint 3: GET /notifications - own feed, newest first, optionally unread only. */
    public PageResponse<NotificationResponse> feed(Long userId, boolean unreadOnly, Pageable pageable) {
        return PageMapper.toPageResponse(notificationRepository.findFeed(userId, unreadOnly, pageable),
                notificationMapper::toResponse);
    }

    /** Sprint 3: PATCH /notifications/{id}/read - marking an already read entry is a no-op. */
    @Transactional
    public NotificationResponse markRead(Long userId, Long notificationId) {
        Notification notification = notificationRepository.findByIdAndUserId(notificationId, userId)
                .orElseThrow(() -> new ResourceNotFoundException("اعلان یافت نشد"));
        if (!notification.isRead()) {
            notification.setRead(true);
            notificationRepository.save(notification);
        }
        return notificationMapper.toResponse(notification);
    }

    /** Sprint 3: POST /notifications/read-all. */
    @Transactional
    public void markAllRead(Long userId) {
        notificationRepository.markAllReadByUserId(userId);
    }

    /** Sprint 4: GET /users/me/data-export - the notification section of the export. */
    public List<NotificationResponse> export(Long userId) {
        return notificationRepository.findByUserIdOrderByCreatedAtDesc(userId).stream()
                .map(notificationMapper::toResponse)
                .toList();
    }

    /**
     * Publishes one in-app notification.
     *
     * <p>In-app rows do not pass through {@code notification_settings}: those settings govern the
     * outbound family channel of a contact, while this feed belongs to the user themself (ERD D29).
     * The mapper has no creation method for {@link Notification}, so the entity is assembled here
     * from its documented constructor; a mapper addition is reported as a gap.</p>
     */
    @Transactional
    public NotificationResponse notify(User recipient, NotificationType type, String title, String body,
                                       NotificationEntityType entityType, Long entityId) {
        Notification notification = new Notification(recipient, type, title, body);
        notification.setEntityType(entityType);
        notification.setEntityId(entityId);
        return notificationMapper.toResponse(notificationRepository.save(notification));
    }

    /** Convenience overload for callers that only hold the recipient id. */
    @Transactional
    public NotificationResponse notify(Long recipientId, NotificationType type, String title, String body,
                                       NotificationEntityType entityType, Long entityId) {
        User recipient = userRepository.findById(recipientId)
                .orElseThrow(() -> new ResourceNotFoundException("کاربر گیرنده یافت نشد"));
        return notify(recipient, type, title, body, entityType, entityId);
    }
}
