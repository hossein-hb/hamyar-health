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
import ir.ArkByte.hamyar.reminder.api.dto.UpdateReminderLeadTimeRequest;
import ir.ArkByte.hamyar.user.api.dto.UpdatePreferencesRequest;
import ir.ArkByte.hamyar.user.domain.FontSize;
import ir.ArkByte.hamyar.user.domain.RoleName;
import ir.ArkByte.hamyar.user.domain.UserPreference;
import jakarta.validation.Validation;
import jakarta.validation.Validator;

/** Bean validation behaviour of the request DTOs, without a Spring context or a database. */
class DtoValidationTest {

    private static final Instant FUTURE = Instant.parse("2099-01-01T10:00:00Z");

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
        assertTrue(valid(register(RoleName.PATIENT, "Secret1234", "0012345678")));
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
    void reminderSettingsRequestMustStayInsideTheDocumentedRange() {
        assertFalse(valid(new UpdateReminderLeadTimeRequest(null, 1, 20)));
        assertFalse(valid(new UpdateReminderLeadTimeRequest(true, null, 20)));
        assertFalse(valid(new UpdateReminderLeadTimeRequest(true, 1, null)));
        assertFalse(valid(new UpdateReminderLeadTimeRequest(true, -1, 20)));
        assertFalse(valid(new UpdateReminderLeadTimeRequest(true, 25, 0)));
        assertFalse(valid(new UpdateReminderLeadTimeRequest(true, 1, 60)));
        assertTrue(valid(new UpdateReminderLeadTimeRequest(true, 1, 20)));
        assertTrue(valid(new UpdateReminderLeadTimeRequest(false, 0, 5)));
        assertTrue(valid(new UpdateReminderLeadTimeRequest(true, 24, 0)));
    }

    @Test
    void inPersonSlotRequiresAnAddress() {
        CreateSlotRequest request = new CreateSlotRequest(FUTURE, FUTURE.plusSeconds(1800),
                SlotSessionType.IN_PERSON, null, null, null);
        assertFalse(valid(request));
    }

    @Test
    void virtualSlotRejectsAnInsecureMeetingUrl() {
        CreateSlotRequest request = new CreateSlotRequest(FUTURE, FUTURE.plusSeconds(1800),
                SlotSessionType.VIRTUAL, null, null, "http://meet.example.com/room");
        assertFalse(valid(request));
    }

    @Test
    void slotMustEndAfterItStarts() {
        CreateSlotRequest request = new CreateSlotRequest(FUTURE, FUTURE.minusSeconds(600),
                SlotSessionType.VIRTUAL, null, null, "https://meet.jit.si/room");
        assertFalse(valid(request));
    }

    @Test
    void inPersonSlotAcceptsAddressIdWithoutLegacyText() {
        CreateSlotRequest request = new CreateSlotRequest(FUTURE, FUTURE.plusSeconds(1800),
                SlotSessionType.IN_PERSON, 77L, null, null);
        assertTrue(valid(request));
    }

    @Test
    void virtualSlotRejectsAddressIdAndLegacyText() {
        assertFalse(valid(new CreateSlotRequest(FUTURE, FUTURE.plusSeconds(1800),
                SlotSessionType.VIRTUAL, 77L, null, null)));
        assertFalse(valid(new CreateSlotRequest(FUTURE, FUTURE.plusSeconds(1800),
                SlotSessionType.VIRTUAL, null, "Clinic address", null)));
    }

    @Test
    void validVirtualSlotPasses() {
        CreateSlotRequest request = new CreateSlotRequest(FUTURE, FUTURE.plusSeconds(1800),
                SlotSessionType.VIRTUAL, null, null, "https://meet.jit.si/room");
        assertTrue(valid(request));
    }

    @Test
    void sharingASummaryRequiresAnAssessment() {
        BookAppointmentRequest withoutAssessment = new BookAppointmentRequest(12L, 345L, null, null,
                true);
        assertFalse(valid(withoutAssessment));

        BookAppointmentRequest withAssessment = new BookAppointmentRequest(12L, 345L, null, 77L,
                true);
        assertTrue(valid(withAssessment));
    }

    @Test
    void bookingReasonIsBoundedAtFiveHundredCharactersAfterTrimming() {
        assertTrue(valid(new BookAppointmentRequest(12L, 345L, null, null, null, "a".repeat(500))));
        assertTrue(valid(new BookAppointmentRequest(12L, 345L, null, null, null,
                " " + "a".repeat(500) + " ")));
        assertTrue(valid(new BookAppointmentRequest(12L, 345L, null, null, null, " ".repeat(501))));
        assertFalse(valid(new BookAppointmentRequest(12L, 345L, null, null, null,
                "a".repeat(501))));
    }

    @Test
    void reminderLeadTimeMustStayInsideTheDocumentedRange() {
        assertFalse(valid(preferences(4)));
        assertTrue(valid(preferences(UserPreference.MIN_REMINDER_LEAD_TIME_MINUTES)));
        assertTrue(valid(preferences(60)));
        assertTrue(valid(preferences(UserPreference.MAX_REMINDER_LEAD_TIME_MINUTES)));
        assertFalse(valid(preferences(1441)));
        assertFalse(valid(preferences(null)));
    }

    @Test
    void shareSummaryRequestValidatesWithoutThrowing() {
        assertDoesNotThrow(() -> validator.validate(new ShareSummaryRequest(77L, Boolean.TRUE)));
        assertTrue(valid(new ShareSummaryRequest(77L, Boolean.TRUE)));
        assertFalse(valid(new ShareSummaryRequest(77L, null)));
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

    private static UpdatePreferencesRequest preferences(Integer leadTimeMinutes) {
        return new UpdatePreferencesRequest(FontSize.MEDIUM, false, true, false, leadTimeMinutes);
    }
}
