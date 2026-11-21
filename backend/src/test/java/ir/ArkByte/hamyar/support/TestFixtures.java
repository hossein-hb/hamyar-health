package ir.ArkByte.hamyar.support;

import static org.junit.jupiter.api.Assertions.assertFalse;

import java.lang.reflect.Field;
import java.lang.reflect.RecordComponent;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;

import ir.ArkByte.hamyar.appointment.domain.Appointment;
import ir.ArkByte.hamyar.appointment.domain.AppointmentStatus;
import ir.ArkByte.hamyar.appointment.domain.BookingProposal;
import ir.ArkByte.hamyar.appointment.domain.BookingProposalStatus;
import ir.ArkByte.hamyar.appointment.domain.ConsultationType;
import ir.ArkByte.hamyar.appointment.domain.DoctorReview;
import ir.ArkByte.hamyar.assessment.domain.AiAssessment;
import ir.ArkByte.hamyar.assessment.domain.AssessmentEngine;
import ir.ArkByte.hamyar.doctor.domain.AvailabilitySlot;
import ir.ArkByte.hamyar.doctor.domain.Doctor;
import ir.ArkByte.hamyar.doctor.domain.SlotSessionType;
import ir.ArkByte.hamyar.doctor.domain.Specialty;
import ir.ArkByte.hamyar.notification.domain.FamilyContact;
import ir.ArkByte.hamyar.notification.domain.Notification;
import ir.ArkByte.hamyar.notification.domain.NotificationChannel;
import ir.ArkByte.hamyar.notification.domain.NotificationEntityType;
import ir.ArkByte.hamyar.notification.domain.NotificationSetting;
import ir.ArkByte.hamyar.notification.domain.NotificationType;
import ir.ArkByte.hamyar.reminder.domain.Reminder;
import ir.ArkByte.hamyar.reminder.domain.ReminderStatus;
import ir.ArkByte.hamyar.reminder.domain.ReminderType;
import ir.ArkByte.hamyar.user.domain.Role;
import ir.ArkByte.hamyar.user.domain.RoleName;
import ir.ArkByte.hamyar.user.domain.User;
import ir.ArkByte.hamyar.user.domain.UserPreference;

/**
 * Builds fully populated entities in memory, without Spring and without a database. Ids and the
 * audit timestamps have no setters on purpose (the database owns them), so the tests set them by
 * reflection.
 */
public final class TestFixtures {

    /** Instant used as "now" by the mapper tests. */
    public static final Instant NOW = Instant.parse("2026-11-09T12:00:00Z");

    /** Instant used as a database creation timestamp. */
    public static final Instant CREATED = Instant.parse("2026-01-01T08:00:00Z");

    /** Component names that must never leak into an API response (ERD D15, D16). */
    private static final Set<String> FORBIDDEN_COMPONENTS = Set.of(
            "nationalId", "passwordHash", "tokenHash", "storageKey",
            "failedLoginAttempts", "lockedUntil", "passwordChangedAt", "oldData", "newData");

    private TestFixtures() {
    }

    public static void setField(Object target, String fieldName, Object value) {
        Class<?> type = target.getClass();
        while (type != null) {
            try {
                Field field = type.getDeclaredField(fieldName);
                field.setAccessible(true);
                field.set(target, value);
                return;
            } catch (NoSuchFieldException notHere) {
                type = type.getSuperclass();
            } catch (IllegalAccessException e) {
                throw new IllegalStateException("cannot set " + fieldName, e);
            }
        }
        throw new IllegalArgumentException("no field " + fieldName + " on " + target.getClass());
    }

    public static Role role(RoleName name) {
        return new Role((short) 1, name);
    }

    public static User user(long id, RoleName roleName) {
        User user = new User("user" + id + "@example.com", "$2a$10$hash", "کاربر " + id,
                "0012345678", role(roleName));
        user.setPhone("09120000000");
        user.setBirthDate(LocalDate.of(1990, 1, 1));
        setField(user, "id", id);
        setField(user, "createdAt", CREATED);
        setField(user, "updatedAt", CREATED);
        return user;
    }

    public static Specialty specialty(int id, String name) {
        Specialty specialty = new Specialty(name);
        setField(specialty, "id", id);
        return specialty;
    }

    public static Doctor doctor(long id, User user, Specialty specialty) {
        Doctor doctor = new Doctor(user, specialty, "LIC-12345");
        doctor.setBio("bio");
        doctor.setClinicAddress("Tehran, Valiasr St");
        doctor.setLatitude(new BigDecimal("35.700000"));
        doctor.setLongitude(new BigDecimal("51.400000"));
        setField(doctor, "id", id);
        setField(doctor, "createdAt", CREATED);
        setField(doctor, "updatedAt", CREATED);
        return doctor;
    }

    public static AvailabilitySlot slot(long id, Doctor doctor) {
        AvailabilitySlot slot = new AvailabilitySlot(doctor, NOW.plusSeconds(86400),
                NOW.plusSeconds(86400 + 1800), SlotSessionType.VIRTUAL);
        slot.setLocationAddress(null);
        slot.setMeetingUrl("https://meet.jit.si/hamyar-" + id);
        setField(slot, "id", id);
        setField(slot, "createdAt", CREATED);
        setField(slot, "updatedAt", CREATED);
        return slot;
    }

    public static Reminder reminder(long id, User user) {
        Reminder reminder = new Reminder(user, "قرص فشار خون");
        reminder.setDescription("بعد از صبحانه");
        reminder.setRemindAt(NOW.plusSeconds(3600));
        reminder.setReminderType(ReminderType.MEDICATION);
        reminder.setStatus(ReminderStatus.CONFIRMED);
        reminder.setNotifyFamily(true);
        reminder.setOriginalText("فردا صبح قرص بخورم");
        setField(reminder, "id", id);
        setField(reminder, "createdAt", CREATED);
        setField(reminder, "updatedAt", CREATED);
        return reminder;
    }

    public static UserPreference preferences(User user) {
        UserPreference preference = new UserPreference(user);
        preference.setFontSize(ir.ArkByte.hamyar.user.domain.FontSize.LARGE);
        preference.setSimpleMode(true);
        preference.setVoiceEnabled(true);
        preference.setHighContrast(true);
        setField(preference, "id", 1L);
        return preference;
    }

    public static FamilyContact contact(long id, User user) {
        FamilyContact contact = new FamilyContact(user, "مریم رضایی");
        contact.setRelationship("دختر");
        contact.setPhone("09123334455");
        contact.setEmail("maryam@example.com");
        setField(contact, "id", id);
        setField(contact, "createdAt", CREATED);
        setField(contact, "updatedAt", CREATED);
        return contact;
    }

    public static NotificationSetting settings(FamilyContact contact) {
        NotificationSetting setting = new NotificationSetting(contact, NotificationChannel.EMAIL);
        setting.setEnabled(true);
        setting.setConsentGiven(true);
        setting.setConsentGivenAt(CREATED);
        setting.setNotifyReminders(true);
        setting.setNotifyAppointments(true);
        setting.setIncludeDetails(false);
        setField(setting, "id", 1L);
        return setting;
    }

    public static Notification notification(long id, User user) {
        Notification notification = new Notification(user, NotificationType.APPOINTMENT_BOOKED,
                "نوبت ثبت شد", "نوبت شما با دکتر تایید شد.");
        notification.setEntityType(NotificationEntityType.APPOINTMENT);
        notification.setEntityId(501L);
        notification.setRead(true);
        setField(notification, "id", id);
        setField(notification, "createdAt", CREATED);
        return notification;
    }

    public static AiAssessment assessment(long id, User user, Specialty specialty) {
        AiAssessment assessment = new AiAssessment(user, "درد قفسه سینه", AssessmentEngine.LLM);
        assessment.setRecommendedSpecialty(specialty);
        assessment.setEmergency(true);
        assessment.setUsefulnessRating((short) 4);
        setField(assessment, "id", id);
        setField(assessment, "createdAt", CREATED);
        return assessment;
    }

    public static Appointment appointment(long id, User patient, Doctor doctor, AvailabilitySlot slot,
                                          AiAssessment assessment) {
        Appointment appointment = new Appointment(patient, doctor, slot, slot.getStartAt(),
                slot.getEndAt(), ConsultationType.VIRTUAL);
        appointment.setStatus(AppointmentStatus.CONFIRMED);
        appointment.setReason("درد قفسه سینه");
        appointment.setAssessment(assessment);
        appointment.setShareSummaryWithDoctor(assessment != null);
        setField(appointment, "id", id);
        setField(appointment, "createdAt", CREATED);
        setField(appointment, "updatedAt", CREATED);
        return appointment;
    }

    public static BookingProposal proposal(long id, User user, Specialty specialty, Doctor doctor,
                                           AvailabilitySlot slot, AiAssessment assessment) {
        BookingProposal proposal = new BookingProposal(user);
        proposal.setSpecialty(specialty);
        proposal.setDoctor(doctor);
        proposal.setSlot(slot);
        proposal.setSessionType(ConsultationType.VIRTUAL);
        proposal.setAssessment(assessment);
        proposal.setOriginalRequest("یه نوبت قلبی می‌خوام");
        proposal.setStatus(BookingProposalStatus.DRAFT);
        setField(proposal, "id", id);
        setField(proposal, "createdAt", CREATED);
        setField(proposal, "updatedAt", CREATED);
        return proposal;
    }

    public static DoctorReview review(long id, Doctor doctor, User patient, Appointment appointment) {
        DoctorReview review = new DoctorReview(doctor, patient, appointment, (short) 5);
        review.setComment("خیلی خوب بود");
        setField(review, "id", id);
        setField(review, "createdAt", CREATED);
        setField(review, "updatedAt", CREATED);
        return review;
    }

    /** Fails when a response record exposes a forbidden component name. */
    public static void assertNoForbiddenComponents(Object response) {
        for (RecordComponent component : response.getClass().getRecordComponents()) {
            assertFalse(FORBIDDEN_COMPONENTS.contains(component.getName()),
                    response.getClass().getSimpleName() + " exposes " + component.getName());
        }
    }

    /** Fails when a mapper holds persistence infrastructure instead of pure mapping state. */
    public static void assertNoPersistenceFields(Class<?> mapperType) {
        for (Field field : mapperType.getDeclaredFields()) {
            String typeName = field.getType().getName();
            assertFalse(typeName.contains("Repository"),
                    mapperType.getSimpleName() + " holds a repository: " + typeName);
            assertFalse(typeName.equals("jakarta.persistence.EntityManager"),
                    mapperType.getSimpleName() + " holds an EntityManager");
        }
    }

    /** Convenience list of a single element. */
    public static <T> List<T> one(T element) {
        return List.of(element);
    }
}
