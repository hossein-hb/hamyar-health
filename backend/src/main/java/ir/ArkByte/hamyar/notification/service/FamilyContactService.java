package ir.ArkByte.hamyar.notification.service;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import ir.ArkByte.hamyar.common.exception.BusinessRuleViolationException;
import ir.ArkByte.hamyar.common.exception.ResourceNotFoundException;
import ir.ArkByte.hamyar.notification.api.dto.FamilyContactRequest;
import ir.ArkByte.hamyar.notification.api.dto.FamilyContactResponse;
import ir.ArkByte.hamyar.notification.api.dto.NotificationResponse;
import ir.ArkByte.hamyar.notification.api.dto.NotificationSettingsRequest;
import ir.ArkByte.hamyar.notification.api.dto.UpdateFamilyContactRequest;
import ir.ArkByte.hamyar.notification.domain.FamilyContact;
import ir.ArkByte.hamyar.notification.domain.NotificationChannel;
import ir.ArkByte.hamyar.notification.domain.NotificationSetting;
import ir.ArkByte.hamyar.notification.domain.NotificationType;
import ir.ArkByte.hamyar.notification.mapper.NotificationMapper;
import ir.ArkByte.hamyar.notification.repository.FamilyContactRepository;
import ir.ArkByte.hamyar.notification.repository.NotificationSettingRepository;
import ir.ArkByte.hamyar.user.domain.User;
import ir.ArkByte.hamyar.user.repository.UserRepository;

/**
 * Family and caregiver contacts with their consent settings (Sprint 3: 3.3.4-3.3.8).
 *
 * <p>A contact is a record, not an account (ERD D3). Enabling it is the consent step (ERD D4), so
 * the settings mapper stamps {@code consentGivenAt} on enable and {@code consentRevokedAt} on
 * disable; the database CHECK {@code ck_notif_enabled_needs_consent} enforces the same rule.</p>
 */
@Service
@Transactional(readOnly = true)
public class FamilyContactService {

    private final FamilyContactRepository familyContactRepository;
    private final NotificationSettingRepository notificationSettingRepository;
    private final UserRepository userRepository;
    private final NotificationMapper notificationMapper;
    private final NotificationService notificationService;
    private final Clock clock;

    public FamilyContactService(FamilyContactRepository familyContactRepository,
                                NotificationSettingRepository notificationSettingRepository,
                                UserRepository userRepository, NotificationMapper notificationMapper,
                                NotificationService notificationService, Clock clock) {
        this.familyContactRepository = familyContactRepository;
        this.notificationSettingRepository = notificationSettingRepository;
        this.userRepository = userRepository;
        this.notificationMapper = notificationMapper;
        this.notificationService = notificationService;
        this.clock = clock;
    }

    /** Sprint 3: POST /contacts - adding a contact with its settings is the consent step. */
    @Transactional
    public FamilyContactResponse create(Long userId, FamilyContactRequest request) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("کاربر یافت نشد"));
        FamilyContact contact = familyContactRepository.save(notificationMapper.toNewContact(request, user));
        NotificationSetting setting = notificationSettingRepository.save(
                notificationMapper.toNewSettings(contact, request.settings(), clock.instant()));
        return notificationMapper.toContactResponse(contact, setting);
    }

    /** Sprint 3: GET /contacts - contacts with their settings, oldest first. */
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
     * Sprint 3: PUT /contacts/{id} - partial contact edit plus optional settings replacement.
     * Disabling the contact revokes consent (ERD D4).
     */
    @Transactional
    public FamilyContactResponse update(Long userId, Long contactId, UpdateFamilyContactRequest request) {
        FamilyContact contact = ownedContact(userId, contactId);
        notificationMapper.applyContact(contact, request);

        NotificationSetting setting = notificationSettingRepository.findByFamilyContactId(contactId)
                .orElse(null);
        NotificationSettingsRequest settingsRequest = request.settings();
        if (settingsRequest != null) {
            requireChannelReachable(contact, settingsRequest.channel());
            if (setting == null) {
                setting = new NotificationSetting(contact, settingsRequest.channel());
            }
            notificationMapper.applySettings(setting, settingsRequest, clock.instant());
            setting = notificationSettingRepository.save(setting);
        }
        return notificationMapper.toContactResponse(contact, setting);
    }

    /** Sprint 3: DELETE /contacts/{id} - settings and delivery log cascade in the database. */
    @Transactional
    public void delete(Long userId, Long contactId) {
        familyContactRepository.delete(ownedContact(userId, contactId));
    }

    /**
     * Sprint 3: POST /contacts/{id}/test-notification.
     *
     * <p>The outbound send is simulated (MVP scope). No {@code notification_deliveries} row is
     * written because that table requires a reminder (ERD D14); the user instead receives a
     * {@code TEST} entry in the in-app feed.</p>
     */
    @Transactional
    public NotificationResponse sendTestNotification(Long userId, Long contactId) {
        FamilyContact contact = ownedContact(userId, contactId);
        Instant now = clock.instant();
        return notificationService.notify(contact.getUser(), NotificationType.TEST,
                "پیام آزمایشی برای " + contact.getFullName(),
                "ارسال آزمایشی در " + now + " شبیه‌سازی شد.", null, null);
    }

    private FamilyContact ownedContact(Long userId, Long contactId) {
        return familyContactRepository.findByIdAndUserId(contactId, userId)
                .orElseThrow(() -> new ResourceNotFoundException("مخاطب یافت نشد"));
    }

    /**
     * {@code ck_family_contact_channel} requires an address, and the API adds that the chosen
     * channel needs its own address (422 BIZ-010).
     */
    private void requireChannelReachable(FamilyContact contact, NotificationChannel channel) {
        if (contact.getPhone() == null && contact.getEmail() == null) {
            throw new BusinessRuleViolationException("برای مخاطب شماره تلفن یا ایمیل لازم است");
        }
        if (channel == NotificationChannel.SMS && contact.getPhone() == null) {
            throw new BusinessRuleViolationException("کانال پیامک به شماره تلفن نیاز دارد");
        }
        if (channel == NotificationChannel.EMAIL && contact.getEmail() == null) {
            throw new BusinessRuleViolationException("کانال ایمیل به نشانی ایمیل نیاز دارد");
        }
    }
}
