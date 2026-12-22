package ir.ArkByte.hamyar.controller;

import static org.hamcrest.Matchers.nullValue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import ir.ArkByte.hamyar.appointment.api.SessionController;
import ir.ArkByte.hamyar.appointment.api.dto.SessionInfoResponse;
import ir.ArkByte.hamyar.appointment.api.dto.SessionLinkRequest;
import ir.ArkByte.hamyar.appointment.api.dto.SessionMeetingResponse;
import ir.ArkByte.hamyar.appointment.domain.AppointmentStatus;
import ir.ArkByte.hamyar.appointment.domain.ConsultationType;
import ir.ArkByte.hamyar.appointment.service.AttendanceReportService;
import ir.ArkByte.hamyar.appointment.service.SessionService;
import ir.ArkByte.hamyar.common.exception.BusinessRuleViolationException;
import ir.ArkByte.hamyar.common.exception.ConflictException;
import ir.ArkByte.hamyar.common.exception.ResourceNotFoundException;
import ir.ArkByte.hamyar.common.exception.SessionWindowException;
import ir.ArkByte.hamyar.user.domain.RoleName;

/** HTTP contract of the session endpoint, including the JaaS block (API 3.5.9). */
@WebMvcTest(SessionController.class)
class SessionControllerTest extends WebMvcTestSupport {

    private static final String APP_ID = "vpaas-magic-cookie-1fc542a3e4414a44b2611668195e2bfe";

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private SessionService sessionService;

    @MockitoBean
    private AttendanceReportService attendanceReportService;

    private SessionInfoResponse virtualWithMeeting() {
        return new SessionInfoResponse(ConsultationType.VIRTUAL, null,
                "https://8x8.vc/" + APP_ID + "/hamyar-4f49",
                new SessionMeetingResponse("8x8.vc", APP_ID, "hamyar-4f49", "signed-token",
                        Instant.parse("2026-11-11T09:30:00Z")),
                Instant.parse("2026-11-11T09:00:00Z"), Instant.parse("2026-11-11T09:30:00Z"),
                AppointmentStatus.CONFIRMED);
    }

    private SessionInfoResponse virtualWithoutMeeting() {
        return new SessionInfoResponse(ConsultationType.VIRTUAL, null, null, null,
                Instant.parse("2026-11-11T09:00:00Z"), Instant.parse("2026-11-11T09:30:00Z"),
                AppointmentStatus.CONFIRMED);
    }

    @Test
    @DisplayName("3.5.9 the doctor receives the room, the token and its expiry")
    void doctorReceivesTheMeetingBlock() throws Exception {
        when(sessionService.session(USER_ID, 501L)).thenReturn(virtualWithMeeting());

        mockMvc.perform(get("/appointments/501/session").with(as(RoleName.DOCTOR)))
                .andExpect(status().isOk())
                .andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(header().string("Pragma", "no-cache"))
                .andExpect(jsonPath("$.meeting.domain").value("8x8.vc"))
                .andExpect(jsonPath("$.meeting.appId").value(APP_ID))
                .andExpect(jsonPath("$.meeting.room").value("hamyar-4f49"))
                .andExpect(jsonPath("$.meeting.roomName").doesNotExist())
                .andExpect(jsonPath("$.meeting.token").value("signed-token"))
                .andExpect(jsonPath("$.meeting.expiresAt").value("2026-11-11T09:30:00Z"))
                .andExpect(jsonPath("$.joinUrl").value("https://8x8.vc/" + APP_ID + "/hamyar-4f49"));
    }

    @Test
    @DisplayName("3.5.9 the patient uses the same endpoint")
    void patientUsesTheSameEndpoint() throws Exception {
        when(sessionService.session(USER_ID, 501L)).thenReturn(virtualWithMeeting());

        mockMvc.perform(get("/appointments/501/session").with(as(RoleName.PATIENT)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.meeting.room").value("hamyar-4f49"));
    }

    @Test
    @DisplayName("3.5.9 an anonymous caller is 401 AUTH-002")
    void anonymousIsUnauthorized() throws Exception {
        mockMvc.perform(get("/appointments/501/session"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("AUTH-002"));
    }

    @Test
    @DisplayName("3.5.9 disabled JaaS answers 200 with persisted data and no joinable meeting")
    void disabledJaasReturnsPersistedSession() throws Exception {
        when(sessionService.session(USER_ID, 501L)).thenReturn(virtualWithoutMeeting());

        mockMvc.perform(get("/appointments/501/session").with(as(RoleName.PATIENT)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.sessionType").value("VIRTUAL"))
                .andExpect(jsonPath("$.startAt").value("2026-11-11T09:00:00Z"))
                .andExpect(jsonPath("$.endAt").value("2026-11-11T09:30:00Z"))
                .andExpect(jsonPath("$.status").value("CONFIRMED"))
                .andExpect(jsonPath("$.joinUrl").value(nullValue()))
                .andExpect(jsonPath("$.meeting").value(nullValue()));
    }

    @Test
    @DisplayName("3.5.9 disabled JaaS answers 200 to the doctor as well")
    void disabledJaasReturnsPersistedSessionToDoctor() throws Exception {
        when(sessionService.session(USER_ID, 501L)).thenReturn(virtualWithoutMeeting());

        mockMvc.perform(get("/appointments/501/session").with(as(RoleName.DOCTOR)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.sessionType").value("VIRTUAL"))
                .andExpect(jsonPath("$.startAt").value("2026-11-11T09:00:00Z"))
                .andExpect(jsonPath("$.endAt").value("2026-11-11T09:30:00Z"))
                .andExpect(jsonPath("$.status").value("CONFIRMED"))
                .andExpect(jsonPath("$.joinUrl").value(nullValue()))
                .andExpect(jsonPath("$.meeting").value(nullValue()));
    }

    @Test
    @DisplayName("3.5.9 an in-person visit returns its address and no meeting data")
    void inPersonSessionCarriesNoMeeting() throws Exception {
        SessionInfoResponse inPerson = new SessionInfoResponse(ConsultationType.IN_PERSON,
                "تهران، ولیعصر", null, null, Instant.parse("2026-11-11T09:00:00Z"),
                Instant.parse("2026-11-11T09:30:00Z"), AppointmentStatus.CONFIRMED);
        when(sessionService.session(USER_ID, 501L)).thenReturn(inPerson);

        mockMvc.perform(get("/appointments/501/session").with(as(RoleName.PATIENT)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.sessionType").value("IN_PERSON"))
                .andExpect(jsonPath("$.locationAddress").value("تهران، ولیعصر"))
                .andExpect(jsonPath("$.joinUrl").value(nullValue()))
                .andExpect(jsonPath("$.meeting").value(nullValue()));
    }

    @Test
    @DisplayName("3.5.9 asking outside the window is 403 AUTH-012")
    void outsideTheWindowIsForbidden() throws Exception {
        when(sessionService.session(USER_ID, 501L)).thenThrow(new SessionWindowException(
                "زود است", Instant.parse("2026-11-11T09:45:00Z")));

        mockMvc.perform(get("/appointments/501/session").with(as(RoleName.PATIENT)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("AUTH-012"));
    }

    @Test
    @DisplayName("3.5.10 replacing the managed room is refused with 422 BIZ-010")
    void replacingTheManagedRoomIsRefused() throws Exception {
        when(sessionService.updateLink(eq(USER_ID), eq(501L), any())).thenThrow(
                new BusinessRuleViolationException("اتاق مدیریت می‌شود"));

        mockMvc.perform(put("/appointments/501/session/link").with(as(RoleName.DOCTOR))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"joinUrl\":\"https://example.com/room\"}"))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value("BIZ-010"));
    }

    @Test
    @DisplayName("3.5.10 with JaaS disabled the doctor saves the link and gets no joinable meeting")
    void disabledJaasUpdateLinkReturnsPersistedSession() throws Exception {
        when(sessionService.updateLink(eq(USER_ID), eq(501L), any()))
                .thenReturn(virtualWithoutMeeting());

        mockMvc.perform(put("/appointments/501/session/link").with(as(RoleName.DOCTOR))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"joinUrl\":\"https://example.com/room\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.sessionType").value("VIRTUAL"))
                .andExpect(jsonPath("$.startAt").value("2026-11-11T09:00:00Z"))
                .andExpect(jsonPath("$.endAt").value("2026-11-11T09:30:00Z"))
                .andExpect(jsonPath("$.status").value("CONFIRMED"))
                .andExpect(jsonPath("$.joinUrl").value(nullValue()))
                .andExpect(jsonPath("$.meeting").value(nullValue()));

        verify(sessionService).updateLink(eq(USER_ID), eq(501L),
                eq(new SessionLinkRequest("https://example.com/room")));
    }

    @Test
    @DisplayName("3.5.10 only a doctor may replace the link")
    void replacingTheLinkIsDoctorOnly() throws Exception {
        mockMvc.perform(put("/appointments/501/session/link").with(as(RoleName.PATIENT))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"joinUrl\":\"https://example.com/room\"}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("AUTH-011"));
    }

    @Test
    @DisplayName("3.5.10 a doctor who does not own the appointment gets 404 RES-001")
    void replacingAForeignLinkIsNotFound() throws Exception {
        when(sessionService.updateLink(eq(USER_ID), eq(501L), any()))
                .thenThrow(new ResourceNotFoundException("نوبت یافت نشد"));

        mockMvc.perform(put("/appointments/501/session/link").with(as(RoleName.DOCTOR))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"joinUrl\":\"https://example.com/room\"}"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("RES-001"));
    }

    @Test
    @DisplayName("3.5.10 an inactive appointment gets 409 BIZ-004")
    void replacingTheLinkOfAnInactiveAppointmentIsConflict() throws Exception {
        when(sessionService.updateLink(eq(USER_ID), eq(501L), any()))
                .thenThrow(ConflictException.invalidState("این نوبت فعال نیست"));

        mockMvc.perform(put("/appointments/501/session/link").with(as(RoleName.DOCTOR))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"joinUrl\":\"https://example.com/room\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("BIZ-004"));
    }

    @Test
    @DisplayName("3.5.10 a non-https link fails validation with 422 VAL-010")
    void replacingTheLinkWithAnInvalidUrlFailsValidation() throws Exception {
        mockMvc.perform(put("/appointments/501/session/link").with(as(RoleName.DOCTOR))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"joinUrl\":\"http://example.com/room\"}"))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value("VAL-010"));
    }
}
