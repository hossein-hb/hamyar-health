package ir.ArkByte.hamyar.notification;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import ir.ArkByte.hamyar.common.exception.NotificationDeliveryException;
import ir.ArkByte.hamyar.notification.domain.Notification;
import ir.ArkByte.hamyar.notification.domain.NotificationEntityType;
import ir.ArkByte.hamyar.notification.domain.NotificationType;
import ir.ArkByte.hamyar.notification.email.EmailMessage;
import ir.ArkByte.hamyar.notification.email.EmailNotificationSender;
import ir.ArkByte.hamyar.notification.email.EmailSendResult;
import ir.ArkByte.hamyar.notification.mapper.NotificationMapper;
import ir.ArkByte.hamyar.notification.repository.NotificationRepository;
import ir.ArkByte.hamyar.notification.service.NotificationService;
import ir.ArkByte.hamyar.support.TestFixtures;
import ir.ArkByte.hamyar.user.domain.RoleName;
import ir.ArkByte.hamyar.user.domain.User;
import ir.ArkByte.hamyar.user.repository.UserRepository;

/** The single notification hub: OTP delivery and the two-channel reminder/appointment messages. */
@ExtendWith(MockitoExtension.class)
class NotificationServiceTest {

    @Mock private NotificationRepository notificationRepository;
    @Mock private UserRepository userRepository;
    @Mock private NotificationMapper notificationMapper;
    @Mock private EmailNotificationSender emailSender;

    private NotificationService notificationService;
    private final User user = TestFixtures.user(1L, RoleName.PATIENT);

    @BeforeEach
    void setUp() {
        notificationService = new NotificationService(notificationRepository, userRepository,
                notificationMapper, emailSender);
    }

    @Test
    @DisplayName("the one-time code is handed to the mail port and never echoed by the message itself")
    void otpIsSentThroughTheMailPort() {
        when(emailSender.send(any(EmailMessage.class))).thenReturn(EmailSendResult.sent());

        notificationService.sendOtp("ali@example.com", "123456");

        ArgumentCaptor<EmailMessage> message = ArgumentCaptor.forClass(EmailMessage.class);
        verify(emailSender).send(message.capture());
        assertEquals("ali@example.com", message.getValue().to());
        assertTrue(message.getValue().body().contains("123456"));
        // EmailMessage.toString() must not leak the body of a code message into a log.
        assertFalse(message.getValue().toString().contains("123456"));
    }

    @Test
    @DisplayName("a rejected OTP mail is reported to the auth layer")
    void rejectedOtpMailIsAnException() {
        when(emailSender.send(any(EmailMessage.class)))
                .thenReturn(EmailSendResult.failed("smtp rejected"));

        assertThrows(NotificationDeliveryException.class,
                () -> notificationService.sendOtp("ali@example.com", "123456"));
    }

    @Test
    @DisplayName("a broken sender is reported as a delivery failure, not as a server error")
    void brokenSenderIsReported() {
        when(emailSender.send(any(EmailMessage.class)))
                .thenThrow(new IllegalStateException("no SMTP"));

        assertThrows(NotificationDeliveryException.class,
                () -> notificationService.sendOtp("ali@example.com", "123456"));
    }

    @Test
    @DisplayName("a due reminder writes a feed row and sends the matching e-mail")
    void reminderTouchesBothChannels() {
        when(notificationRepository.save(any(Notification.class)))
                .thenAnswer(call -> call.getArgument(0));
        when(emailSender.send(any(EmailMessage.class))).thenReturn(EmailSendResult.sent());

        notificationService.notifyReminder(user, 4L, "ناشتا بودن", TestFixtures.NOW.plusSeconds(600));

        ArgumentCaptor<Notification> saved = ArgumentCaptor.forClass(Notification.class);
        verify(notificationRepository).save(saved.capture());
        assertEquals(NotificationType.REMINDER_DUE, saved.getValue().getNotificationType());
        assertEquals(NotificationEntityType.REMINDER, saved.getValue().getEntityType());
        assertEquals(4L, saved.getValue().getEntityId());
        assertTrue(saved.getValue().getBody().contains("ناشتا بودن"));

        ArgumentCaptor<EmailMessage> email = ArgumentCaptor.forClass(EmailMessage.class);
        verify(emailSender).send(email.capture());
        assertEquals("user1@example.com", email.getValue().to());
        assertTrue(email.getValue().body().contains("ناشتا بودن"));
    }

    @Test
    @DisplayName("an appointment event reaches the patient's feed and mailbox")
    void appointmentTouchesBothChannels() {
        when(notificationRepository.save(any(Notification.class)))
                .thenAnswer(call -> call.getArgument(0));
        when(emailSender.send(any(EmailMessage.class))).thenReturn(EmailSendResult.sent());

        notificationService.notifyAppointment(user, NotificationType.APPOINTMENT_BOOKED,
                "نوبت ثبت شد", "نوبت شما ثبت شد.", 501L, TestFixtures.NOW.plusSeconds(3600));

        ArgumentCaptor<Notification> saved = ArgumentCaptor.forClass(Notification.class);
        verify(notificationRepository).save(saved.capture());
        assertEquals(NotificationType.APPOINTMENT_BOOKED,
                saved.getValue().getNotificationType());
        assertEquals(NotificationEntityType.APPOINTMENT, saved.getValue().getEntityType());
        assertEquals(501L, saved.getValue().getEntityId());

        ArgumentCaptor<EmailMessage> email = ArgumentCaptor.forClass(EmailMessage.class);
        verify(emailSender).send(email.capture());
        assertEquals("نوبت جدید در همراه‌یار", email.getValue().subject());
    }

    @Test
    @DisplayName("a failed appointment e-mail does not lose the in-app notification")
    void failedEmailKeepsTheFeedRow() {
        when(notificationRepository.save(any(Notification.class)))
                .thenAnswer(call -> call.getArgument(0));
        when(emailSender.send(any(EmailMessage.class)))
                .thenThrow(new IllegalStateException("SMTP down"));

        notificationService.notifyAppointment(user, NotificationType.APPOINTMENT_CANCELLED,
                "نوبت لغو شد", "نوبت لغو شد.", 501L, TestFixtures.NOW);

        verify(notificationRepository).save(any(Notification.class));
    }
}
