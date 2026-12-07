package ir.ArkByte.hamyar.dto;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Instant;
import java.util.List;

import org.junit.jupiter.api.Test;

import ir.ArkByte.hamyar.appointment.api.dto.BookAppointmentRequest;
import ir.ArkByte.hamyar.appointment.domain.ConsultationType;
import ir.ArkByte.hamyar.assessment.api.dto.AssessmentResponse;
import ir.ArkByte.hamyar.assessment.api.dto.NextStepSuggestion;
import ir.ArkByte.hamyar.common.exception.ErrorResponse;
import ir.ArkByte.hamyar.common.exception.FieldErrorResponse;
import ir.ArkByte.hamyar.common.web.PageResponse;
import ir.ArkByte.hamyar.doctor.api.dto.DoctorSlotResponse;
import ir.ArkByte.hamyar.doctor.domain.SlotSessionType;
import ir.ArkByte.hamyar.notification.api.dto.NotificationResponse;
import ir.ArkByte.hamyar.notification.domain.NotificationType;
import ir.ArkByte.hamyar.reminder.api.dto.ReminderResponse;
import ir.ArkByte.hamyar.reminder.api.dto.UpdateReminderLeadTimeRequest;
import ir.ArkByte.hamyar.reminder.domain.ReminderStatus;
import ir.ArkByte.hamyar.reminder.domain.ReminderType;
import tools.jackson.databind.json.JsonMapper;

/** JSON contract of the DTOs, using the Jackson 3 mapper that Spring Boot 4.1 puts on the classpath. */
class DtoJsonTest {

    private static final JsonMapper MAPPER = JsonMapper.builder().build();

    private static final Instant REMIND_AT = Instant.parse("2026-11-07T04:30:00Z");

    @Test
    void reminderSettingsRequestRoundTripsWithTheSwitchAndTheHoursAndMinutes() {
        UpdateReminderLeadTimeRequest request = new UpdateReminderLeadTimeRequest(true, 1, 20);

        String json = MAPPER.writeValueAsString(request);

        assertTrue(json.contains("\"active\":true"), json);
        assertTrue(json.contains("\"hours\":1"), json);
        assertTrue(json.contains("\"minutes\":20"), json);
        assertFalse(json.contains("totalMinutes"), json);
        assertEquals(request, MAPPER.readValue(json, UpdateReminderLeadTimeRequest.class));
    }

    @Test
    void reminderResponseRoundTrips() {
        ReminderResponse response = new ReminderResponse(11L, "یادآوری نوبت", "قبل از آزمایش",
                REMIND_AT, ReminderType.APPOINTMENT, ReminderStatus.CONFIRMED, 501L,
                REMIND_AT.plusSeconds(3600), 80, false, true, 1, 20, false, REMIND_AT, REMIND_AT);

        String json = MAPPER.writeValueAsString(response);

        assertTrue(json.contains("\"status\":\"CONFIRMED\""), json);
        assertTrue(json.contains("\"leadTimeMinutes\":80"), json);
        assertTrue(json.contains("\"active\":true"), json);
        assertTrue(json.contains("\"remindBeforeHours\":1"), json);
        assertTrue(json.contains("\"appointmentStartAt\""), json);
        assertFalse(json.contains("\"source\""), json);
        assertEquals(response, MAPPER.readValue(json, ReminderResponse.class));
    }

    @Test
    void pageResponseRoundTrips() {
        PageResponse<String> page = new PageResponse<>(List.of("a", "b"), 0, 20, 2, 1);

        String json = MAPPER.writeValueAsString(page);

        assertTrue(json.contains("\"totalElements\":2"), json);
        assertEquals(page, MAPPER.readValue(json, PageResponse.class));
    }

    @Test
    void errorResponseUsesAnIsoTimestampAndNoRejectedValue() {
        ErrorResponse error = new ErrorResponse(REMIND_AT, 422, "VAL-010", "اعتبارسنجی ناموفق",
                List.of(new FieldErrorResponse("email", "must be a valid email")));

        String json = MAPPER.writeValueAsString(error);

        assertTrue(json.contains("\"timestamp\":\"2026-11-07T04:30:00Z\""), json);
        assertFalse(json.contains("rejectedValue"), json);
        assertEquals(error, MAPPER.readValue(json, ErrorResponse.class));
    }

    @Test
    void bookAppointmentRequestRoundTripsWithoutExposingItsRuleMethod() {
        BookAppointmentRequest request = new BookAppointmentRequest(12L, 345L,
                ConsultationType.VIRTUAL, 77L, true);

        String json = MAPPER.writeValueAsString(request);

        assertFalse(json.contains("\"notifyFamily\""), json);
        assertTrue(json.contains("\"sessionType\":\"VIRTUAL\""), json);
        assertFalse(json.contains("shareSummaryConsistent"), json);
        assertEquals(request, MAPPER.readValue(json, BookAppointmentRequest.class));
    }

    @Test
    void booleanComponentsKeepTheirIsPrefix() {
        DoctorSlotResponse slot = new DoctorSlotResponse(7L, REMIND_AT, REMIND_AT,
                SlotSessionType.VIRTUAL, "Tehran", true, "https://meet.jit.si/room", true, 501L);
        String slotJson = MAPPER.writeValueAsString(slot);
        assertTrue(slotJson.contains("\"isOpen\":true"), slotJson);
        assertTrue(slotJson.contains("\"isBookable\":true"), slotJson);
        assertFalse(slotJson.contains("\"open\""), slotJson);

        AssessmentResponse assessment = new AssessmentResponse(77L, "درد قفسه سینه", null, true,
                "message", "disclaimer", NextStepSuggestion.EMERGENCY_CARE, null, REMIND_AT);
        assertTrue(MAPPER.writeValueAsString(assessment).contains("\"isEmergency\":true"));

        NotificationResponse notification = new NotificationResponse(3L,
                NotificationType.APPOINTMENT_BOOKED, "title", "body", null, null, true, REMIND_AT);
        assertTrue(MAPPER.writeValueAsString(notification).contains("\"isRead\":true"));
    }
}
