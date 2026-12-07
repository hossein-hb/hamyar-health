package ir.ArkByte.hamyar.controller;

import static org.hamcrest.Matchers.containsString;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import ir.ArkByte.hamyar.common.exception.ResourceNotFoundException;
import ir.ArkByte.hamyar.reminder.api.ReminderController;
import ir.ArkByte.hamyar.reminder.api.dto.ReminderResponse;
import ir.ArkByte.hamyar.reminder.api.dto.UpdateReminderLeadTimeRequest;
import ir.ArkByte.hamyar.reminder.domain.ReminderStatus;
import ir.ArkByte.hamyar.reminder.domain.ReminderType;
import ir.ArkByte.hamyar.reminder.service.ReminderService;
import ir.ArkByte.hamyar.user.domain.RoleName;

/**
 * HTTP contract of the reminder edits (API 2.2.6-2.2.10).
 *
 * <p>A reminder is created, re-timed and cancelled by the booking flow, so the user has exactly one
 * edit: its switch and its offset (hours + minutes), {@code PATCH /reminders/{id}/lead-time}. There
 * is no {@code PUT /reminders/{id}}; a client that sends one must be told so with {@code 405}, never
 * with a {@code 500}.</p>
 */
@WebMvcTest(ReminderController.class)
class ReminderControllerTest extends WebMvcTestSupport {

    private static final long REMINDER_ID = 11L;

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private ReminderService reminderService;

    private ReminderResponse reminderResponse(boolean active) {
        return new ReminderResponse(REMINDER_ID, "یادآوری نوبت دکتر مریم احمدی", null,
                NOW.minusSeconds(3_600), ReminderType.APPOINTMENT,
                active ? ReminderStatus.CONFIRMED : ReminderStatus.DISMISSED,
                501L, NOW.plusSeconds(3_600), 80, true, active, 1, 20, false, NOW, NOW);
    }

    @Test
    @DisplayName("2.2.10 the switch and the hours+minutes are delegated and answered with the reminder")
    void settingsAreDelegated() throws Exception {
        when(reminderService.setLeadTime(eq(USER_ID), eq(REMINDER_ID),
                any(UpdateReminderLeadTimeRequest.class))).thenReturn(reminderResponse(true));

        mockMvc.perform(patch("/reminders/" + REMINDER_ID + "/lead-time")
                        .with(as(RoleName.PATIENT))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"active\":true,\"hours\":1,\"minutes\":20}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(REMINDER_ID))
                .andExpect(jsonPath("$.active").value(true))
                .andExpect(jsonPath("$.leadTimeMinutes").value(80))
                .andExpect(jsonPath("$.remindBeforeHours").value(1))
                .andExpect(jsonPath("$.remindBeforeMinutes").value(20));

        verify(reminderService).setLeadTime(USER_ID, REMINDER_ID,
                new UpdateReminderLeadTimeRequest(true, 1, 20));
    }

    @Test
    @DisplayName("2.2.10 switching the reminder off is stored as well")
    void inactiveSettingsAreDelegated() throws Exception {
        when(reminderService.setLeadTime(eq(USER_ID), eq(REMINDER_ID),
                any(UpdateReminderLeadTimeRequest.class))).thenReturn(reminderResponse(false));

        mockMvc.perform(patch("/reminders/" + REMINDER_ID + "/lead-time")
                        .with(as(RoleName.PATIENT))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"active\":false,\"hours\":1,\"minutes\":20}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.active").value(false))
                .andExpect(jsonPath("$.status").value("DISMISSED"));

        verify(reminderService).setLeadTime(USER_ID, REMINDER_ID,
                new UpdateReminderLeadTimeRequest(false, 1, 20));
    }

    @Test
    @DisplayName("PUT /reminders/{id} is 405 VAL-001 with the Allow header, not a 500")
    void putOnTheReminderIsMethodNotAllowed() throws Exception {
        // The path itself only serves GET; the edit lives under /reminders/{id}/lead-time, so the
        // Allow header names GET and the client learns which method it can actually use there.
        mockMvc.perform(put("/reminders/" + REMINDER_ID)
                        .with(as(RoleName.PATIENT))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"x\",\"remindAt\":\"2026-11-20T09:00:00Z\"}"))
                .andExpect(status().isMethodNotAllowed())
                .andExpect(header().string("Allow", containsString("GET")))
                .andExpect(jsonPath("$.status").value(405))
                .andExpect(jsonPath("$.code").value("VAL-001"))
                .andExpect(jsonPath("$.fieldErrors").isArray());

        verify(reminderService, never()).setLeadTime(any(), any(), any());
    }

    @Test
    @DisplayName("2.2.10 a minute that is not a minute part is 422 and changes nothing")
    void minuteAboveFiftyNineIsUnprocessable() throws Exception {
        mockMvc.perform(patch("/reminders/" + REMINDER_ID + "/lead-time")
                        .with(as(RoleName.PATIENT))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"active\":true,\"hours\":1,\"minutes\":60}"))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.code").value("VAL-010"))
                .andExpect(jsonPath("$.fieldErrors[0].field").value("minutes"));

        verify(reminderService, never()).setLeadTime(any(), any(), any());
    }

    @Test
    @DisplayName("2.2.10 a negative hour is 422 and changes nothing")
    void negativeHourIsUnprocessable() throws Exception {
        mockMvc.perform(patch("/reminders/" + REMINDER_ID + "/lead-time")
                        .with(as(RoleName.PATIENT))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"active\":true,\"hours\":-1,\"minutes\":0}"))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.code").value("VAL-010"))
                .andExpect(jsonPath("$.fieldErrors[0].field").value("hours"));

        verify(reminderService, never()).setLeadTime(any(), any(), any());
    }

    @Test
    @DisplayName("2.2.10 another account's reminder is 404 RES-001")
    void reminderOfAnotherAccountIsNotFound() throws Exception {
        when(reminderService.setLeadTime(eq(USER_ID), eq(99L),
                any(UpdateReminderLeadTimeRequest.class)))
                .thenThrow(new ResourceNotFoundException("یادآور یافت نشد"));

        mockMvc.perform(patch("/reminders/99/lead-time")
                        .with(as(RoleName.PATIENT))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"active\":true,\"hours\":2,\"minutes\":0}"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("RES-001"));
    }

    @Test
    @DisplayName("2.2.10 an anonymous edit is 401 and never reaches the service")
    void anonymousEditIsUnauthorized() throws Exception {
        mockMvc.perform(patch("/reminders/" + REMINDER_ID + "/lead-time")
                        .with(csrfToken())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"active\":true,\"hours\":2,\"minutes\":0}"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("AUTH-002"));

        verify(reminderService, never()).setLeadTime(any(), any(), any());
    }
}
