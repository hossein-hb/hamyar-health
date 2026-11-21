package ir.ArkByte.hamyar.notification;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import ir.ArkByte.hamyar.appointment.domain.Appointment;
import ir.ArkByte.hamyar.common.exception.BusinessRuleViolationException;
import ir.ArkByte.hamyar.doctor.domain.Doctor;
import ir.ArkByte.hamyar.doctor.domain.Specialty;
import ir.ArkByte.hamyar.notification.domain.DeliveryType;
import ir.ArkByte.hamyar.notification.domain.FamilyContact;
import ir.ArkByte.hamyar.notification.domain.NotificationChannel;
import ir.ArkByte.hamyar.notification.domain.NotificationDelivery;
import ir.ArkByte.hamyar.notification.domain.NotificationSetting;
import ir.ArkByte.hamyar.notification.domain.NotificationType;
import ir.ArkByte.hamyar.notification.email.EmailMessage;
import ir.ArkByte.hamyar.notification.email.EmailNotificationSender;
import ir.ArkByte.hamyar.notification.email.EmailSendResult;
import ir.ArkByte.hamyar.notification.repository.FamilyContactRepository;
import ir.ArkByte.hamyar.notification.repository.NotificationDeliveryRepository;
import ir.ArkByte.hamyar.notification.repository.NotificationSettingRepository;
import ir.ArkByte.hamyar.notification.service.FamilyNotificationService;
import ir.ArkByte.hamyar.notification.service.NotificationService;
import ir.ArkByte.hamyar.support.TestFixtures;
import ir.ArkByte.hamyar.user.domain.RoleName;
import ir.ArkByte.hamyar.user.domain.User;

/** Eligibility, consent and rate-limit rules of the single dispatch path (phase 4). */
@ExtendWith(MockitoExtension.class)
class FamilyNotificationServiceTest {

    @Mock private FamilyContactRepository familyContactRepository;
    @Mock private NotificationSettingRepository settingRepository;
    @Mock private NotificationDeliveryRepository deliveryRepository;
    @Mock private NotificationService notificationService;
    @Mock private EmailNotificationSender sender;

    private FamilyNotificationService service;
    private User patient;
    private FamilyContact verifiedContact;
    private FamilyContact pendingContact;

    @BeforeEach
    void setUp() {
        service = new FamilyNotificationService(familyContactRepository, settingRepository,
                deliveryRepository, notificationService, sender,
                Clock.fixed(TestFixtures.NOW, ZoneOffset.UTC), Duration.ofHours(24),
                Duration.ofMinutes(5), 5);

        patient = TestFixtures.user(10L, RoleName.PATIENT);
        verifiedContact = TestFixtures.contact(5L, patient);
        verifiedContact.markVerificationSent("hash", TestFixtures.NOW.plusSeconds(60), TestFixtures.NOW);
        verifiedContact.verify(TestFixtures.NOW);
        pendingContact = TestFixtures.contact(6L, patient);

        lenient().when(sender.send(any(EmailMessage.class))).thenReturn(EmailSendResult.sent());
    }

    @Test
    @DisplayName("appointment emails reach only verified, consented and enabled contacts")
    void appointmentNotificationFiltersEligibleContacts() {
        NotificationSetting verifiedSetting = enabledSetting(verifiedContact, true);
        NotificationSetting pendingSetting = enabledSetting(pendingContact, true);
        when(familyContactRepository.findByUserIdOrderByCreatedAtAsc(patient.getId()))
                .thenReturn(List.of(verifiedContact, pendingContact));
        when(settingRepository.findByFamilyContactIdIn(any()))
                .thenReturn(List.of(verifiedSetting, pendingSetting));

        service.notifyAppointment(appointment(), NotificationType.APPOINTMENT_BOOKED);

        ArgumentCaptor<EmailMessage> message = ArgumentCaptor.forClass(EmailMessage.class);
        verify(sender).send(message.capture());
        assertTrue(message.getValue().to().contains("maryam"));
        assertFalse(message.getValue().body().contains("دکتر مریم احمدی"),
                "details are omitted unless the contact asked for them");
    }

    @Test
    @DisplayName("an opted-out or disabled contact is skipped without calling the sender")
    void consentAndEnableFlagsAreRequired() {
        NotificationSetting disabled = enabledSetting(verifiedContact, false);
        when(familyContactRepository.findByUserIdOrderByCreatedAtAsc(patient.getId()))
                .thenReturn(List.of(verifiedContact));
        when(settingRepository.findByFamilyContactIdIn(any())).thenReturn(List.of(disabled));

        service.notifyAppointment(appointment(), NotificationType.APPOINTMENT_RESCHEDULED);

        verify(sender, never()).send(any());
    }

    @Test
    @DisplayName("a test message is refused for an unverified contact")
    void testMessageNeedsVerification() {
        assertThrows(BusinessRuleViolationException.class, () -> service.sendTest(pendingContact));
        verify(sender, never()).send(any());
    }

    @Test
    @DisplayName("the hourly cap of test messages is enforced")
    void testMessageIsRateLimited() {
        when(deliveryRepository.countByFamilyContactIdAndNotificationTypeAndCreatedAtAfter(
                anyLong(), eq(DeliveryType.TEST), any())).thenReturn(5L);

        assertThrows(BusinessRuleViolationException.class, () -> service.sendTest(verifiedContact));
    }

    @Test
    @DisplayName("a test message is sent and recorded once")
    void testMessageIsSentAndRecorded() {
        when(deliveryRepository.countByFamilyContactIdAndNotificationTypeAndCreatedAtAfter(
                anyLong(), eq(DeliveryType.TEST), any())).thenReturn(0L);

        service.sendTest(verifiedContact);

        verify(sender).send(any(EmailMessage.class));
        ArgumentCaptor<NotificationDelivery> delivery =
                ArgumentCaptor.forClass(NotificationDelivery.class);
        verify(deliveryRepository).save(delivery.capture());
        assertTrue(delivery.getValue().getNotificationType() == DeliveryType.TEST);
    }

    @Test
    @DisplayName("the verification cooldown suppresses a second send")
    void verificationResendRespectsTheCooldown() {
        assertTrue(service.sendVerification(pendingContact, true));
        assertFalse(service.sendVerification(pendingContact, false));
        verify(sender).send(any(EmailMessage.class));
    }

    private NotificationSetting enabledSetting(FamilyContact contact, boolean enabled) {
        NotificationSetting setting = new NotificationSetting(contact, NotificationChannel.EMAIL);
        setting.setEnabled(enabled);
        setting.setConsentGiven(enabled);
        setting.setConsentGivenAt(enabled ? TestFixtures.NOW : null);
        setting.setNotifyAppointments(true);
        setting.setNotifyReminders(true);
        return setting;
    }

    private Appointment appointment() {
        User doctorUser = TestFixtures.user(20L, RoleName.DOCTOR);
        Specialty specialty = TestFixtures.specialty(3, "Cardiology");
        Doctor doctor = TestFixtures.doctor(20L, doctorUser, specialty);
        return TestFixtures.appointment(501L, patient, doctor, TestFixtures.slot(5L, doctor), null);
    }
}
