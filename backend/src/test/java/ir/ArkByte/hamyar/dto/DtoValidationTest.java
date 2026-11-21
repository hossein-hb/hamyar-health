package ir.ArkByte.hamyar.dto;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import ir.ArkByte.hamyar.admin.api.dto.AdminRejectDoctorRequest;
import ir.ArkByte.hamyar.appointment.api.dto.BookAppointmentRequest;
import ir.ArkByte.hamyar.appointment.api.dto.ShareSummaryRequest;
import ir.ArkByte.hamyar.auth.api.dto.DoctorRegisterRequest;
import ir.ArkByte.hamyar.auth.api.dto.RegisterRequest;
import ir.ArkByte.hamyar.doctor.api.dto.CreateSlotRequest;
import ir.ArkByte.hamyar.doctor.domain.SlotSessionType;
import ir.ArkByte.hamyar.notification.api.dto.ContactOptOutRequest;
import ir.ArkByte.hamyar.notification.api.dto.ContactVerificationRequest;
import ir.ArkByte.hamyar.notification.api.dto.FamilyContactRequest;
import ir.ArkByte.hamyar.notification.api.dto.NotificationSettingsRequest;
import ir.ArkByte.hamyar.notification.domain.NotificationChannel;
import ir.ArkByte.hamyar.reminder.api.dto.CreateReminderRequest;
import ir.ArkByte.hamyar.reminder.domain.RepeatRule;
import ir.ArkByte.hamyar.reminder.domain.ReminderType;
import ir.ArkByte.hamyar.user.domain.RoleName;
import jakarta.validation.Validation;
import jakarta.validation.Validator;

/** Bean validation behaviour of the request DTOs, without a Spring context or a database. */
class DtoValidationTest {

    private static final Instant FUTURE = Instant.parse("2099-01-01T10:00:00Z");
    private static final Instant PAST = Instant.parse("2000-01-01T10:00:00Z");

    private static Validator validator;

    @BeforeAll
    static void createValidator() {
        validator = Validation.buildDefaultValidatorFactory().getValidator();
    }

    private static boolean valid(Object dto) {
        return validator.validate(dto).isEmpty();
    }

    @Test
    void validRegistrationPasses() {
        assertTrue(valid(register(RoleName.ELDERLY, "Secret1234", "0012345678")));
    }

    @Test
    void persianDigitNationalIdIsAccepted() {
        assertTrue(valid(register(RoleName.PATIENT, "Secret1234", "۰۰۱۲۳۴۵۶۷۸")));
    }

    @Test
    void arabicIndicNationalIdIsAccepted() {
        assertTrue(valid(register(RoleName.PATIENT, "Secret1234", "٠٠١٢٣٤٥٦٧٨")));
    }

    @Test
    void passwordWithoutDigitIsRejected() {
        assertFalse(valid(register(RoleName.PATIENT, "SecretPassword", "0012345678")));
    }

    @Test
    void passwordWithoutLetterIsRejected() {
        assertFalse(valid(register(RoleName.PATIENT, "1234567890", "0012345678")));
    }

    @Test
    void passwordLongerThan72CharactersIsRejected() {
        assertFalse(valid(register(RoleName.PATIENT, "A1" + "a".repeat(71), "0012345678")));
    }

    @Test
    void adminCannotSelfRegister() {
        assertFalse(valid(register(RoleName.ADMIN, "Secret1234", "0012345678")));
    }

    @Test
    void doctorRegistrationRequiresSpecialtyAndCompleteCoordinates() {
        assertTrue(valid(doctorRegister(new BigDecimal("35.7"), new BigDecimal("51.4"))));
        assertFalse(valid(doctorRegister(new BigDecimal("35.7"), null)));
        assertFalse(valid(doctorRegister(null, new BigDecimal("51.4"))));
    }

    @Test
    void reminderRequiresTitleTypeAndFutureTime() {
        assertTrue(valid(reminder("قرص فشار خون", ReminderType.MEDICATION, FUTURE)));
        assertFalse(valid(reminder("   ", ReminderType.MEDICATION, FUTURE)));
        assertFalse(valid(reminder("قرص فشار خون", null, FUTURE)));
        assertFalse(valid(reminder("قرص فشار خون", ReminderType.MEDICATION, PAST)));
    }

    @Test
    void inPersonSlotRequiresAnAddress() {
        CreateSlotRequest request = new CreateSlotRequest(FUTURE, FUTURE.plusSeconds(1800),
                SlotSessionType.IN_PERSON, null, null);
        assertFalse(valid(request));
    }

    @Test
    void virtualSlotRejectsAnInsecureMeetingUrl() {
        CreateSlotRequest request = new CreateSlotRequest(FUTURE, FUTURE.plusSeconds(1800),
                SlotSessionType.VIRTUAL, null, "http://meet.example.com/room");
        assertFalse(valid(request));
    }

    @Test
    void slotMustEndAfterItStarts() {
        CreateSlotRequest request = new CreateSlotRequest(FUTURE, FUTURE.minusSeconds(600),
                SlotSessionType.VIRTUAL, null, "https://meet.jit.si/room");
        assertFalse(valid(request));
    }

    @Test
    void validVirtualSlotPasses() {
        CreateSlotRequest request = new CreateSlotRequest(FUTURE, FUTURE.plusSeconds(1800),
                SlotSessionType.VIRTUAL, null, "https://meet.jit.si/room");
        assertTrue(valid(request));
    }

    @Test
    void sharingASummaryRequiresAnAssessment() {
        BookAppointmentRequest withoutAssessment = new BookAppointmentRequest(12L, 345L, null, null,
                true, false, null);
        assertFalse(valid(withoutAssessment));

        BookAppointmentRequest withAssessment = new BookAppointmentRequest(12L, 345L, null, 77L,
                true, true, java.util.List.of(1440, 60));
        assertTrue(valid(withAssessment));
    }

    @Test
    void bookingOffsetsMustBePositiveAndBounded() {
        assertFalse(valid(new BookAppointmentRequest(12L, 345L, null, null, null, null,
                java.util.List.of(0))));
        assertFalse(valid(new BookAppointmentRequest(12L, 345L, null, null, null, null,
                java.util.List.of(43201))));
    }

    @Test
    void shareSummaryRequestValidatesWithoutThrowing() {
        assertDoesNotThrow(() -> validator.validate(new ShareSummaryRequest(77L, Boolean.TRUE)));
        assertTrue(valid(new ShareSummaryRequest(77L, Boolean.TRUE)));
        assertFalse(valid(new ShareSummaryRequest(77L, null)));
    }

    @Test
    void familyContactAlwaysRequiresAnEmail() {
        NotificationSettingsRequest email = new NotificationSettingsRequest(NotificationChannel.EMAIL,
                true, true, true, false);
        assertFalse(valid(new FamilyContactRequest("مریم رضایی", "دختر", "09123334455", null,
                email)));
        assertFalse(valid(new FamilyContactRequest("مریم رضایی", "دختر", null, " ", email)));
        assertTrue(valid(new FamilyContactRequest("مریم رضایی", "دختر", "09123334455",
                "maryam@example.com", email)));
    }

    @Test
    void verificationAndOptOutBodiesRequireAToken() {
        assertFalse(valid(new ContactVerificationRequest("  ")));
        assertTrue(valid(new ContactVerificationRequest("token-value")));
        assertFalse(valid(new ContactOptOutRequest(null)));
        assertTrue(valid(new ContactOptOutRequest("token-value")));
    }

    @Test
    void rejectionReasonIsRequired() {
        assertFalse(valid(new AdminRejectDoctorRequest("   ")));
        assertTrue(valid(new AdminRejectDoctorRequest("مدرک ناخواناست")));
    }

    private static RegisterRequest register(RoleName role, String password, String nationalId) {
        return new RegisterRequest("ali@example.com", password, "علی رضایی", nationalId,
                "09121234567", role, LocalDate.of(1955, 3, 12), "signup-token");
    }

    private static DoctorRegisterRequest doctorRegister(BigDecimal latitude, BigDecimal longitude) {
        return new DoctorRegisterRequest("doctor@example.com", "Secret1234", "دکتر مریم احمدی",
                "0012345678", "09121234567", LocalDate.of(1980, 5, 5), 4, "LIC-123", "bio",
                "Tehran", latitude, longitude, null, "signup-token");
    }

    private static CreateReminderRequest reminder(String title, ReminderType type, Instant remindAt) {
        return new CreateReminderRequest(title, "بعد از صبحانه", remindAt, type, RepeatRule.DAILY,
                false);
    }
}
