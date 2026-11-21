package ir.ArkByte.hamyar.notification.service;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import ir.ArkByte.hamyar.common.exception.BusinessRuleViolationException;
import ir.ArkByte.hamyar.common.exception.ConflictException;
import ir.ArkByte.hamyar.common.exception.ResourceNotFoundException;
import ir.ArkByte.hamyar.notification.api.dto.FamilyContactRequest;
import ir.ArkByte.hamyar.notification.api.dto.FamilyContactResponse;
import ir.ArkByte.hamyar.notification.api.dto.NotificationResponse;
import ir.ArkByte.hamyar.notification.api.dto.NotificationSettingsRequest;
import ir.ArkByte.hamyar.notification.api.dto.UpdateFamilyContactRequest;
import ir.ArkByte.hamyar.notification.domain.FamilyContact;
import ir.ArkByte.hamyar.notification.domain.NotificationSetting;
import ir.ArkByte.hamyar.notification.domain.NotificationType;
import ir.ArkByte.hamyar.notification.mapper.NotificationMapper;
import ir.ArkByte.hamyar.notification.repository.FamilyContactRepository;
import ir.ArkByte.hamyar.notification.repository.NotificationSettingRepository;
import ir.ArkByte.hamyar.user.domain.User;
import ir.ArkByte.hamyar.user.repository.UserRepository;

/**
 * Family and caregiver contacts with their consent settings (Sprint 3: 3.3.4-3.3.8, phase 4).
 *
 * <p>A contact is a record, not an account (ERD D3). Email is the only channel, so a contact is
 * created with a mandatory address that it must confirm through the emailed single-use token; only
 * {@link FamilyNotificationService} sends messages and it requires both the owner's enable flag and
 * the contact's confirmation.</p>
 *
 * <p>A changed email address restarts verification: the old confirmation and the old token belong to
 * the old address and must not carry over.</p>
 */
@Service
@Transactional(readOnly = true)
public class FamilyContactService {

    private final FamilyContactRepository familyContactRepository;
    private final NotificationSettingRepository notificationSettingRepository;
    private final UserRepository userRepository;
    private final NotificationMapper notificationMapper;
    private final NotificationService notificationService;
    private final FamilyNotificationService familyNotificationService;
    private final Clock clock;
    private final int maxContacts;

    public FamilyContactService(FamilyContactRepository familyContactRepository,
                                NotificationSettingRepository notificationSettingRepository,
                                UserRepository userRepository, NotificationMapper notificationMapper,
                                NotificationService notificationService,
                                FamilyNotificationService familyNotificationService, Clock clock,
                                @Value("${hamyar.family.max-contacts-per-user:10}") int maxContacts) {
        this.familyContactRepository = familyContactRepository;
        this.notificationSettingRepository = notificationSettingRepository;
        this.userRepository = userRepository;
        this.notificationMapper = notificationMapper;
        this.notificationService = notificationService;
        this.familyNotificationService = familyNotificationService;
        this.clock = clock;
        this.maxContacts = maxContacts;
    }

    /**
     * POST /contacts - the contact is stored and a verification email is sent in the same
     * transaction, so a contact never exists without an issued token.
     */
    @Transactional
    public FamilyContactResponse create(Long userId, FamilyContactRequest request) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("کاربر یافت نشد"));
        if (familyContactRepository.countByUserId(userId) >= maxContacts) {
            throw new BusinessRuleViolationException("تعداد مخاطبان خانواده به سقف مجاز رسیده است");
        }

        String email = normalizeEmail(request.email());
        if (familyContactRepository.existsByUserIdAndEmailIgnoreCase(userId, email)) {
            throw ConflictException.duplicate("این نشانی ایمیل قبلاً برای مخاطب دیگری ثبت شده است");
        }

        FamilyContact contact = familyContactRepository.save(
                notificationMapper.toNewContact(withEmail(request, email), user));
        NotificationSetting setting = notificationSettingRepository.save(
                notificationMapper.toNewSettings(contact, request.settings(), clock.instant()));
        familyNotificationService.sendVerification(contact, true);
        return notificationMapper.toContactResponse(contact, setting);
    }

    /** GET /contacts - contacts with their settings, oldest first. */
    public List<FamilyContactResponse> list(Long userId) {
        List<FamilyContact> contacts = familyContactRepository.findByUserIdOrderByCreatedAtAsc(userId);
        if (contacts.isEmpty()) {
            return List.of();
        }
        Map<Long, NotificationSetting> settingsByContact = notificationSettingRepository
                .findByFamilyContactIdIn(contacts.stream().map(FamilyContact::getId).toList()).stream()
                .collect(Collectors.toMap(setting -> setting.getFamilyContact().getId(),
                        Function.identity()));
        return contacts.stream()
                .map(contact -> notificationMapper.toContactResponse(contact,
                        settingsByContact.get(contact.getId())))
                .toList();
    }

    /**
     * PUT /contacts/{id} - partial contact edit plus optional settings replacement. Disabling the
     * contact revokes consent (ERD D4); changing the email restarts verification.
     */
    @Transactional
    public FamilyContactResponse update(Long userId, Long contactId, UpdateFamilyContactRequest request) {
        FamilyContact contact = ownedContact(userId, contactId);

        String email = request.email() == null ? null : normalizeEmail(request.email());
        if (email != null && !email.equalsIgnoreCase(contact.getEmail())) {
            if (familyContactRepository.existsByUserIdAndEmailIgnoreCaseAndIdNot(userId, email,
                    contactId)) {
                throw ConflictException.duplicate(
                        "این نشانی ایمیل قبلاً برای مخاطب دیگری ثبت شده است");
            }
            notificationMapper.applyContact(contact, new UpdateFamilyContactRequest(
                    request.fullName(), request.relationship(), request.phone(), email, null));
            contact.resetToPending();
            familyNotificationService.sendVerification(contact, true);
        } else {
            notificationMapper.applyContact(contact, request);
        }

        NotificationSetting setting = notificationSettingRepository.findByFamilyContactId(contactId)
                .orElse(null);
        NotificationSettingsRequest settingsRequest = request.settings();
        if (settingsRequest != null) {
            if (setting == null) {
                setting = new NotificationSetting(contact, settingsRequest.channel());
            }
            notificationMapper.applySettings(setting, settingsRequest, clock.instant());
            setting = notificationSettingRepository.save(setting);
        }
        return notificationMapper.toContactResponse(contact, setting);
    }

    /** DELETE /contacts/{id} - settings and delivery log cascade in the database. */
    @Transactional
    public void delete(Long userId, Long contactId) {
        familyContactRepository.delete(ownedContact(userId, contactId));
    }

    /**
     * POST /contacts/{id}/verification - issues a new token.
     *
     * <p>The cooldown of {@link FamilyNotificationService} answers 422 instead of silently sending
     * nothing, so the owner knows to wait.</p>
     */
    @Transactional
    public FamilyContactResponse resendVerification(Long userId, Long contactId) {
        FamilyContact contact = ownedContact(userId, contactId);
        if (contact.isVerified()) {
            throw new BusinessRuleViolationException("این مخاطب قبلاً تأیید شده است");
        }
        if (!familyNotificationService.sendVerification(contact, false)) {
            throw new BusinessRuleViolationException(
                    "ارسال دوباره زودتر از موعد مجاز است؛ لطفاً کمی بعد تلاش کنید");
        }
        NotificationSetting setting = notificationSettingRepository.findByFamilyContactId(contactId)
                .orElse(null);
        return notificationMapper.toContactResponse(contact, setting);
    }

    /**
     * POST /contacts/verify - the public endpoint the contact reaches from the email.
     *
     * <p>Unknown, expired and already-used tokens are rejected (422) with the same message, so the
     * endpoint cannot be used to probe which addresses exist. An expired token moves the contact to
     * EXPIRED in its own transaction, because this one rolls back when the error is thrown.</p>
     */
    @Transactional
    public FamilyContactResponse verify(String token) {
        FamilyContact contact = familyNotificationService.byVerificationToken(token)
                .orElseThrow(() -> new BusinessRuleViolationException(
                        "کد تأیید نامعتبر یا منقضی شده است"));
        if (contact.isVerified()) {
            return response(contact);
        }
        Instant now = clock.instant();
        if (!contact.hasUsableToken(now)) {
            familyNotificationService.expireVerification(contact.getId());
            throw new BusinessRuleViolationException("کد تأیید نامعتبر یا منقضی شده است");
        }

        contact.verify(now);
        familyContactRepository.save(contact);
        NotificationSetting setting = notificationSettingRepository
                .findByFamilyContactId(contact.getId()).orElse(null);
        if (setting != null) {
            notificationMapper.alignConsentAfterVerification(setting, now);
            notificationSettingRepository.save(setting);
        }
        return notificationMapper.toContactResponse(contact, setting);
    }

    /**
     * POST /contacts/opt-out - the contact withdraws its consent from the email itself.
     *
     * <p>Idempotent: repeating the request keeps the original revocation instant.</p>
     */
    @Transactional
    public FamilyContactResponse optOut(String token) {
        FamilyContact contact = familyNotificationService.byOptOutToken(token)
                .orElseThrow(() -> new BusinessRuleViolationException("کد لغو رضایت نامعتبر است"));
        Instant now = clock.instant();
        contact.revoke();
        familyContactRepository.save(contact);

        NotificationSetting setting = notificationSettingRepository
                .findByFamilyContactId(contact.getId()).orElse(null);
        notificationMapper.revokeConsent(setting, now);
        if (setting != null) {
            notificationSettingRepository.save(setting);
        }
        return notificationMapper.toContactResponse(contact, setting);
    }

    /**
     * POST /contacts/{id}/test-notification - a real (stubbed) email through the single dispatch
     * path, plus the in-app confirmation of the owner.
     */
    @Transactional
    public NotificationResponse sendTestNotification(Long userId, Long contactId) {
        FamilyContact contact = ownedContact(userId, contactId);
        familyNotificationService.sendTest(contact);
        return notificationService.notify(contact.getUser(), NotificationType.TEST,
                "پیام آزمایشی برای " + contact.getFullName(),
                "پیام آزمایشی از طریق ایمیل ارسال شد.", null, null);
    }

    private FamilyContactResponse response(FamilyContact contact) {
        return notificationMapper.toContactResponse(contact,
                notificationSettingRepository.findByFamilyContactId(contact.getId()).orElse(null));
    }

    private FamilyContact ownedContact(Long userId, Long contactId) {
        return familyContactRepository.findByIdAndUserId(contactId, userId)
                .orElseThrow(() -> new ResourceNotFoundException("مخاطب یافت نشد"));
    }

    /** {@code ck_family_contact_email} requires the stored address to be trimmed and lower case. */
    static String normalizeEmail(String email) {
        return email == null ? null : email.trim().toLowerCase(java.util.Locale.ROOT);
    }

    private static FamilyContactRequest withEmail(FamilyContactRequest request, String email) {
        return new FamilyContactRequest(request.fullName(), request.relationship(),
                request.phone(), email, request.settings());
    }
}
