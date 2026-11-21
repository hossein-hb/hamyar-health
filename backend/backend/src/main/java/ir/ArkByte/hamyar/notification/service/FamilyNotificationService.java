package ir.ArkByte.hamyar.notification.service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import ir.ArkByte.hamyar.appointment.domain.Appointment;
import ir.ArkByte.hamyar.common.exception.BusinessRuleViolationException;
import ir.ArkByte.hamyar.notification.domain.DeliveryType;
import ir.ArkByte.hamyar.notification.domain.FamilyContact;
import ir.ArkByte.hamyar.notification.domain.NotificationChannel;
import ir.ArkByte.hamyar.notification.domain.NotificationDelivery;
import ir.ArkByte.hamyar.notification.domain.NotificationSetting;
import ir.ArkByte.hamyar.notification.domain.NotificationType;
import ir.ArkByte.hamyar.notification.email.EmailMessage;
import ir.ArkByte.hamyar.notification.email.EmailNotificationSender;
import ir.ArkByte.hamyar.notification.email.EmailSendResult;
import ir.ArkByte.hamyar.notification.email.EmailTemplates;
import ir.ArkByte.hamyar.notification.repository.FamilyContactRepository;
import ir.ArkByte.hamyar.notification.repository.NotificationDeliveryRepository;
import ir.ArkByte.hamyar.notification.repository.NotificationSettingRepository;

/**
 * The single dispatch path for every email the product sends to a family contact (phase 4).
 *
 * <p>Responsibilities, in order: pick the eligible contacts, require VERIFIED, require a live
 * consent, require the settings of the message type, build the text according to
 * {@code includeDetails}, send through {@link EmailNotificationSender} and record the attempt in
 * {@code notification_deliveries}.</p>
 *
 * <p>Transaction boundaries: appointment traffic is dispatched in a {@code REQUIRES_NEW}
 * transaction so a mail failure - or a later rollback of the booking - can neither abort the send
 * nor lose the delivery record. Verification joins the caller's transaction because the contact row
 * is brand new and not visible to another transaction yet.</p>
 */
@Service
public class FamilyNotificationService {

    private static final Logger log = LoggerFactory.getLogger(FamilyNotificationService.class);
    private static final SecureRandom RANDOM = new SecureRandom();
    private static final Base64.Encoder BASE64_URL = Base64.getUrlEncoder().withoutPadding();

    private final FamilyContactRepository familyContactRepository;
    private final NotificationSettingRepository settingRepository;
    private final NotificationDeliveryRepository deliveryRepository;
    private final NotificationService notificationService;
    private final EmailNotificationSender emailSender;
    private final Clock clock;
    private final Duration verificationTokenTtl;
    private final Duration resendCooldown;
    private final int testNotificationsPerHour;

    /** Per-contact timestamp of the last test message (simple in-process rate limit). */
    private final Map<Long, Instant> lastTestSent = new ConcurrentHashMap<>();
    /** Per-contact timestamp of the last verification message. */
    private final Map<Long, Instant> lastVerificationSent = new ConcurrentHashMap<>();

    public FamilyNotificationService(FamilyContactRepository familyContactRepository,
                                     NotificationSettingRepository settingRepository,
                                     NotificationDeliveryRepository deliveryRepository,
                                     NotificationService notificationService,
                                     EmailNotificationSender emailSender, Clock clock,
                                     @Value("${hamyar.family.verification-token-ttl:PT24H}")
                                     Duration verificationTokenTtl,
                                     @Value("${hamyar.family.verification-resend-cooldown:PT5M}")
                                     Duration resendCooldown,
                                     @Value("${hamyar.family.test-notification-max-per-hour:5}")
                                     int testNotificationsPerHour) {
        this.familyContactRepository = familyContactRepository;
        this.settingRepository = settingRepository;
        this.deliveryRepository = deliveryRepository;
        this.notificationService = notificationService;
        this.emailSender = emailSender;
        this.clock = clock;
        this.verificationTokenTtl = verificationTokenTtl;
        this.resendCooldown = resendCooldown;
        this.testNotificationsPerHour = testNotificationsPerHour;
    }

    /**
     * Issues a fresh single-use token and emails it to the contact.
     *
     * <p>Joins the caller's transaction: a new contact is not committed yet.</p>
     *
     * @return false when the cooldown suppressed the resend
     */
    @Transactional(propagation = Propagation.REQUIRED)
    public boolean sendVerification(FamilyContact contact, boolean force) {
        Instant now = clock.instant();
        if (!force && contact.getVerificationLastSentAt() != null
                && contact.getVerificationLastSentAt().plus(resendCooldown).isAfter(now)) {
            return false;
        }
        Instant last = lastVerificationSent.get(contact.getId());
        if (!force && last != null && last.plus(resendCooldown).isAfter(now)) {
            return false;
        }

        String token = randomToken();
        contact.markVerificationSent(sha256(token), now.plus(verificationTokenTtl), now);
        String optOutToken = rotateOptOutToken(contact);
        EmailMessage message = EmailTemplates.verification(contact, token, optOutToken);
        deliver(contact, DeliveryType.VERIFICATION, message, null, now);
        lastVerificationSent.put(contact.getId(), now);
        return true;
    }

    /** Test message: only a verified contact, with a simple hourly cap. */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void sendTest(FamilyContact contact) {
        if (!contact.isVerified()) {
            throw new BusinessRuleViolationException("این مخاطب هنوز تأیید نشده است");
        }
        Instant now = clock.instant();
        Instant last = lastTestSent.get(contact.getId());
        long recent = deliveryRepository.countByFamilyContactIdAndNotificationTypeAndCreatedAtAfter(
                contact.getId(), DeliveryType.TEST, now.minus(Duration.ofHours(1)));
        if (recent >= testNotificationsPerHour
                || (last != null && last.plus(Duration.ofMinutes(60 / Math.max(testNotificationsPerHour, 1)))
                        .isAfter(now))) {
            throw new BusinessRuleViolationException("سقف ارسال پیام آزمایشی رعایت نشده است");
        }
        lastTestSent.put(contact.getId(), now);
        deliver(contact, DeliveryType.TEST, EmailTemplates.test(contact), null, now);
    }

    /**
     * Emails every eligible contact of the patient about an appointment event.
     *
     * <p>Called after booking, rescheduling and cancellation. Runs in its own transaction: one
     * failing recipient must neither stop the others nor roll back the booking.</p>
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void notifyAppointment(Appointment appointment, NotificationType event) {
        DeliveryType type = switch (event) {
            case APPOINTMENT_BOOKED -> DeliveryType.APPOINTMENT_BOOKED;
            case APPOINTMENT_RESCHEDULED -> DeliveryType.APPOINTMENT_RESCHEDULED;
            case APPOINTMENT_CANCELLED -> DeliveryType.APPOINTMENT_CANCELLED;
            default -> null;
        };
        if (type == null) {
            return;
        }
        List<FamilyContact> contacts = familyContactRepository
                .findByUserIdOrderByCreatedAtAsc(appointment.getPatient().getId());
        if (contacts.isEmpty()) {
            return;
        }
        Map<Long, NotificationSetting> settings = settingsOf(contacts);
        Instant now = clock.instant();
        for (FamilyContact contact : contacts) {
            NotificationSetting setting = settings.get(contact.getId());
            if (!eligible(contact, setting, type)) {
                continue;
            }
            String details = Boolean.TRUE.equals(setting.isIncludeDetails())
                    ? "پزشک: " + appointment.getDoctor().getUser().getFullName()
                    : null;
            EmailMessage message = EmailTemplates.appointment(contact, type, details,
                    appointment.getStartAt());
            deliver(contact, type, message, null, now);
        }
    }

    /** Reminder email; the automatic trigger is the (out of scope) scheduler. */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void notifyReminder(ir.ArkByte.hamyar.reminder.domain.Reminder reminder) {
        List<FamilyContact> contacts = familyContactRepository
                .findByUserIdOrderByCreatedAtAsc(reminder.getUser().getId());
        Map<Long, NotificationSetting> settings = settingsOf(contacts);
        Instant now = clock.instant();
        for (FamilyContact contact : contacts) {
            NotificationSetting setting = settings.get(contact.getId());
            if (!eligible(contact, setting, DeliveryType.REMINDER)) {
                continue;
            }
            String title = Boolean.TRUE.equals(setting.isIncludeDetails()) ? reminder.getTitle() : null;
            deliver(contact, DeliveryType.REMINDER,
                    EmailTemplates.reminder(contact, title, reminder.getRemindAt()), reminder, now);
        }
    }

    /** A contact is eligible only when every rule of the flow holds at once. */
    private boolean eligible(FamilyContact contact, NotificationSetting setting, DeliveryType type) {
        if (contact == null || setting == null) {
            return false;
        }
        if (!contact.isVerified() || !setting.isEnabled() || !setting.isConsentGiven()) {
            return false;
        }
        if (contact.getEmail() == null || contact.getEmail().isBlank()) {
            return false;
        }
        boolean enabledForType = switch (type) {
            case REMINDER -> setting.isNotifyReminders();
            case APPOINTMENT_BOOKED, APPOINTMENT_RESCHEDULED, APPOINTMENT_CANCELLED ->
                    setting.isNotifyAppointments();
            case TEST, VERIFICATION -> true;
        };
        return setting.getChannel() == NotificationChannel.EMAIL && enabledForType;
    }

    private Map<Long, NotificationSetting> settingsOf(List<FamilyContact> contacts) {
        if (contacts.isEmpty()) {
            return Map.of();
        }
        return settingRepository.findByFamilyContactIdIn(
                        contacts.stream().map(FamilyContact::getId).toList()).stream()
                .collect(java.util.stream.Collectors.toMap(
                        setting -> setting.getFamilyContact().getId(), setting -> setting));
    }

    /** Sends one message and always records the attempt, whatever the sender answers. */
    private void deliver(FamilyContact contact, DeliveryType type, EmailMessage message,
                         ir.ArkByte.hamyar.reminder.domain.Reminder reminder, Instant now) {
        boolean sent = false;
        String reason = null;
        try {
            EmailSendResult result = emailSender.send(message);
            sent = result != null && result.delivered();
            reason = result == null ? "sender returned nothing" : result.reason();
        } catch (RuntimeException exception) {
            // One broken recipient must not stop the remaining ones.
            log.warn("email delivery failed for contact {}: {}", contact.getId(),
                    exception.getMessage());
            reason = "sender error: " + exception.getClass().getSimpleName();
        }

        NotificationDelivery delivery = reminder == null
                ? new NotificationDelivery(contact, type)
                : new NotificationDelivery(reminder, contact, NotificationChannel.EMAIL);
        delivery.setNotificationType(type);
        delivery.setRecipientEmail(contact.getEmail());
        delivery.recordAttempt(sent, reason, now);
        deliveryRepository.save(delivery);

        if (sent) {
            notificationService.notify(contact.getUser(), NotificationType.FAMILY_NOTIFICATION_SENT,
                    "پیام برای " + contact.getFullName() + " ارسال شد",
                    "پیام از طریق ایمیل ارسال شد.", null, null);
        }
    }

    private String rotateOptOutToken(FamilyContact contact) {
        String token = randomToken();
        contact.setOptOutTokenHash(sha256(token));
        return token;
    }

    private static String randomToken() {
        byte[] bytes = new byte[32];
        RANDOM.nextBytes(bytes);
        return BASE64_URL.encodeToString(bytes);
    }

    /** SHA-256 hex; matches the column length of 64 and the rule "store only the hash". */
    public static String sha256(String value) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest(value.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 is not available in this JVM", exception);
        }
    }

    /**
     * Marks an expired token in its own transaction.
     *
     * <p>The verifying request rolls back when it reports the error, so the EXPIRED state would be
     * lost there; this method commits it independently.</p>
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void expireVerification(Long contactId) {
        familyContactRepository.findById(contactId).ifPresent(contact -> {
            contact.expireVerification();
            familyContactRepository.save(contact);
        });
    }

    /** Verification token lookup used by the public endpoint. */
    public Optional<FamilyContact> byVerificationToken(String token) {
        if (token == null || token.isBlank()) {
            return Optional.empty();
        }
        return familyContactRepository.findByVerificationTokenHash(sha256(token));
    }

    /** Opt-out token lookup used by the public endpoint. */
    public Optional<FamilyContact> byOptOutToken(String token) {
        if (token == null || token.isBlank()) {
            return Optional.empty();
        }
        return familyContactRepository.findByOptOutTokenHash(sha256(token));
    }
}
