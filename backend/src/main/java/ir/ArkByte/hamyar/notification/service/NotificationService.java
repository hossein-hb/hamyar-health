package ir.ArkByte.hamyar.notification.service;

import java.time.Instant;
import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import ir.ArkByte.hamyar.common.exception.NotificationDeliveryException;
import ir.ArkByte.hamyar.common.exception.ResourceNotFoundException;
import ir.ArkByte.hamyar.common.mapper.PageMapper;
import ir.ArkByte.hamyar.common.web.PageResponse;
import ir.ArkByte.hamyar.notification.api.dto.NotificationResponse;
import ir.ArkByte.hamyar.notification.domain.Notification;
import ir.ArkByte.hamyar.notification.domain.NotificationEntityType;
import ir.ArkByte.hamyar.notification.domain.NotificationType;
import ir.ArkByte.hamyar.notification.email.EmailMessage;
import ir.ArkByte.hamyar.notification.email.EmailNotificationSender;
import ir.ArkByte.hamyar.notification.email.EmailSendResult;
import ir.ArkByte.hamyar.notification.email.EmailTemplates;
import ir.ArkByte.hamyar.notification.mapper.NotificationMapper;
import ir.ArkByte.hamyar.notification.repository.NotificationRepository;
import ir.ArkByte.hamyar.user.domain.User;
import ir.ArkByte.hamyar.user.repository.UserRepository;

/**
 * The notification hub of the product: the in-app feed of each user and the single path through
 * which every e-mail leaves the server.
 *
 * <p>Two kinds of traffic live here. In-app rows are the durable contract of the feed (ERD D29) and
 * are always written; the matching e-mail is best effort, so a dead SMTP server degrades the
 * product instead of failing an appointment. The one exception is a one-time code: the caller
 * cannot continue without it, so {@link #sendOtp(String, String)} reports the failure as
 * {@link NotificationDeliveryException}.</p>
 *
 * <p>No other service may use {@link EmailNotificationSender}; keeping the port private to this
 * class is what makes the "no direct e-mail" rule enforceable.</p>
 */
@Service
@Transactional(readOnly = true)
public class NotificationService {

    private static final Logger log = LoggerFactory.getLogger(NotificationService.class);

    private final NotificationRepository notificationRepository;
    private final UserRepository userRepository;
    private final NotificationMapper notificationMapper;
    private final EmailNotificationSender emailSender;

    public NotificationService(NotificationRepository notificationRepository,
                               UserRepository userRepository, NotificationMapper notificationMapper,
                               EmailNotificationSender emailSender) {
        this.notificationRepository = notificationRepository;
        this.userRepository = userRepository;
        this.notificationMapper = notificationMapper;
        this.emailSender = emailSender;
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

    /** Publishes one in-app notification of the feed. */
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
        return notify(requireUser(recipientId), type, title, body, entityType, entityId);
    }

    /**
     * Appointment event: the in-app row is written and a matching e-mail is attempted.
     *
     * <p>Failure of the e-mail is logged, never thrown: the booking itself already succeeded and
     * the feed still tells the user what happened.</p>
     */
    @Transactional
    public void notifyAppointment(User recipient, NotificationType type, String title, String body,
                                  Long appointmentId, Instant startAt) {
        notify(recipient, type, title, body, NotificationEntityType.APPOINTMENT, appointmentId);
        sendQuietly(EmailTemplates.appointment(recipient.getEmail(), type, body, startAt));
    }

    /** Due reminder: feed row plus a best-effort e-mail to the owner's mailbox. */
    @Transactional
    public void notifyReminder(User recipient, Long reminderId, String title, Instant remindAt) {
        notify(recipient, NotificationType.REMINDER_DUE, "یادآوری: " + title,
                "زمان یادآوری «" + title + "» فرا رسید.",
                NotificationEntityType.REMINDER, reminderId);
        sendQuietly(EmailTemplates.reminder(recipient.getEmail(), title, remindAt));
    }

    /**
     * The one-time code of registration and password reset.
     *
     * <p>The code only ever travels in the e-mail body: it is not logged and never returned by this
     * method. A failed send is reported so the auth flow can tell the user to retry.</p>
     *
     * @throws NotificationDeliveryException when the mail provider rejected the message
     */
    public void sendOtp(String email, String code) {
        EmailMessage message = EmailTemplates.otp(email, code);
        EmailSendResult result;
        try {
            result = emailSender.send(message);
        } catch (RuntimeException exception) {
            log.warn("OTP email to {} failed: {}", email, exception.getClass().getSimpleName());
            throw new NotificationDeliveryException(
                    "ارسال ایمیل تایید ناموفق بود؛ دوباره تلاش کنید", exception);
        }
        if (result == null || !result.delivered()) {
            log.warn("OTP email to {} was not delivered: {}", email,
                    result == null ? "sender returned nothing" : result.reason());
            throw new NotificationDeliveryException("ارسال ایمیل تایید ناموفق بود؛ دوباره تلاش کنید");
        }
    }

    private void sendQuietly(EmailMessage message) {
        try {
            EmailSendResult result = emailSender.send(message);
            if (result == null || !result.delivered()) {
                log.warn("email to {} was not delivered: {}", message.to(),
                        result == null ? "sender returned nothing" : result.reason());
            }
        } catch (RuntimeException exception) {
            log.warn("email to {} failed: {}", message.to(), exception.getClass().getSimpleName());
        }
    }

    private User requireUser(Long userId) {
        return userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("کاربر گیرنده یافت نشد"));
    }
}
