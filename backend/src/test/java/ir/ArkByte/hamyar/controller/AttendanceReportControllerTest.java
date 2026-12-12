package ir.ArkByte.hamyar.controller;

import static org.hamcrest.Matchers.nullValue;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import ir.ArkByte.hamyar.appointment.api.SessionController;
import ir.ArkByte.hamyar.appointment.api.dto.AttendanceParticipantResponse;
import ir.ArkByte.hamyar.appointment.api.dto.AttendanceReportResponse;
import ir.ArkByte.hamyar.appointment.api.dto.AttendanceWebhookStateResponse;
import ir.ArkByte.hamyar.appointment.domain.AttendanceReportStatus;
import ir.ArkByte.hamyar.appointment.service.AttendanceReportService;
import ir.ArkByte.hamyar.appointment.service.SessionService;
import ir.ArkByte.hamyar.common.exception.BusinessRuleViolationException;
import ir.ArkByte.hamyar.common.exception.ResourceNotFoundException;
import ir.ArkByte.hamyar.user.domain.RoleName;

/**
 * HTTP contract of the attendance report (P2-08): the payload, the two-party rule and the error
 * mapping of the real security chain.
 */
@WebMvcTest(SessionController.class)
class AttendanceReportControllerTest extends WebMvcTestSupport {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private SessionService sessionService;

    @MockitoBean
    private AttendanceReportService attendanceReportService;

    private AttendanceReportResponse incompleteReport() {
        return new AttendanceReportResponse(501L, 456L,
                Instant.parse("2026-12-11T10:00:00Z"), Instant.parse("2026-12-11T10:45:00Z"),
                2700L, AttendanceReportStatus.INCOMPLETE, 0,
                new AttendanceWebhookStateResponse(1, 0, 0, 0, 5, 2),
                List.of(
                        new AttendanceParticipantResponse(RoleName.DOCTOR,
                                Instant.parse("2026-12-11T10:02:00Z"),
                                Instant.parse("2026-12-11T10:40:00Z"),
                                2100L, new BigDecimal("77.78"),
                                2, 1, 1, 0, 0),
                        new AttendanceParticipantResponse(RoleName.PATIENT,
                                null, null, 0L, new BigDecimal("0.00"),
                                0, 0, 0, 0, 0)));
    }

    @Test
    @DisplayName("the doctor reads the report with ISO-8601 times and a two-decimal percentage")
    void doctorReadsTheReport() throws Exception {
        when(attendanceReportService.report(USER_ID, 501L)).thenReturn(incompleteReport());

        mockMvc.perform(get("/appointments/501/attendance-report").with(as(RoleName.DOCTOR)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.appointmentId").value(501))
                .andExpect(jsonPath("$.virtualSessionId").value(456))
                .andExpect(jsonPath("$.scheduledStartAt").value("2026-12-11T10:00:00Z"))
                .andExpect(jsonPath("$.scheduledEndAt").value("2026-12-11T10:45:00Z"))
                .andExpect(jsonPath("$.scheduledDurationSeconds").value(2700))
                .andExpect(jsonPath("$.reportStatus").value("INCOMPLETE"))
                .andExpect(jsonPath("$.unresolvedConnectionCount").value(0))
                .andExpect(jsonPath("$.webhookProcessing.pendingCount").value(1))
                .andExpect(jsonPath("$.webhookProcessing.processingCount").value(0))
                .andExpect(jsonPath("$.webhookProcessing.retryWaitingCount").value(0))
                .andExpect(jsonPath("$.webhookProcessing.failedCount").value(0))
                .andExpect(jsonPath("$.webhookProcessing.processedCount").value(5))
                .andExpect(jsonPath("$.webhookProcessing.ignoredCount").value(2))
                .andExpect(jsonPath("$.participants[0].role").value("DOCTOR"))
                .andExpect(jsonPath("$.participants[0].firstJoinAt")
                        .value("2026-12-11T10:02:00Z"))
                .andExpect(jsonPath("$.participants[0].lastLeaveAt")
                        .value("2026-12-11T10:40:00Z"))
                .andExpect(jsonPath("$.participants[0].attendedDurationSeconds").value(2100))
                .andExpect(jsonPath("$.participants[0].attendancePercentage").value(77.78))
                .andExpect(jsonPath("$.participants[0].connectionCount").value(2))
                .andExpect(jsonPath("$.participants[0].completeConnectionCount").value(1))
                .andExpect(jsonPath("$.participants[0].openConnectionCount").value(1))
                .andExpect(jsonPath("$.participants[0].unknownJoinConnectionCount").value(0))
                .andExpect(jsonPath("$.participants[0].invalidConnectionCount").value(0));
    }

    @Test
    @DisplayName("the patient uses the same endpoint")
    void patientReadsTheReport() throws Exception {
        when(attendanceReportService.report(USER_ID, 501L)).thenReturn(incompleteReport());

        mockMvc.perform(get("/appointments/501/attendance-report").with(as(RoleName.PATIENT)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.participants[1].role").value("PATIENT"));
    }

    @Test
    @DisplayName("an absent value stays null and is never sent as zero")
    void absentValuesStayNull() throws Exception {
        when(attendanceReportService.report(USER_ID, 501L)).thenReturn(incompleteReport());

        mockMvc.perform(get("/appointments/501/attendance-report").with(as(RoleName.PATIENT)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.participants[1].firstJoinAt").value(nullValue()))
                .andExpect(jsonPath("$.participants[1].lastLeaveAt").value(nullValue()));
    }

    @Test
    @DisplayName("a not calculable report sends null durations and no percentage")
    void notCalculableSendsNulls() throws Exception {
        when(attendanceReportService.report(USER_ID, 501L)).thenReturn(new AttendanceReportResponse(
                501L, null, Instant.parse("2026-12-11T10:00:00Z"),
                Instant.parse("2026-12-11T10:00:00Z"), null,
                AttendanceReportStatus.NOT_CALCULABLE, 0,
                new AttendanceWebhookStateResponse(0, 0, 0, 0, 0, 0),
                List.of(new AttendanceParticipantResponse(RoleName.DOCTOR, null, null, 0L, null,
                        0, 0, 0, 0, 0))));

        mockMvc.perform(get("/appointments/501/attendance-report").with(as(RoleName.DOCTOR)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.virtualSessionId").value(nullValue()))
                .andExpect(jsonPath("$.scheduledDurationSeconds").value(nullValue()))
                .andExpect(jsonPath("$.reportStatus").value("NOT_CALCULABLE"))
                .andExpect(jsonPath("$.participants[0].attendancePercentage").value(nullValue()));
    }

    @Test
    @DisplayName("no JaaS identifier, token, room or webhook data is exposed")
    void noInternalJaaSData() throws Exception {
        when(attendanceReportService.report(USER_ID, 501L)).thenReturn(incompleteReport());

        mockMvc.perform(get("/appointments/501/attendance-report").with(as(RoleName.DOCTOR)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.participants[0].userId").doesNotExist())
                .andExpect(jsonPath("$.participants[0].participantId").doesNotExist())
                .andExpect(jsonPath("$.participants[0].participantJid").doesNotExist())
                .andExpect(jsonPath("$.participants[0].token").doesNotExist())
                .andExpect(jsonPath("$.meeting").doesNotExist())
                .andExpect(jsonPath("$.room").doesNotExist())
                .andExpect(jsonPath("$.rawBody").doesNotExist())
                .andExpect(jsonPath("$.webhookProcessing.eventId").doesNotExist())
                .andExpect(jsonPath("$.webhookProcessing.roomName").doesNotExist())
                .andExpect(jsonPath("$.webhookProcessing.appId").doesNotExist())
                .andExpect(jsonPath("$.webhookProcessing.signature").doesNotExist());
    }

    @Test
    @DisplayName("an anonymous caller is 401 AUTH-002")
    void anonymousIsUnauthorized() throws Exception {
        mockMvc.perform(get("/appointments/501/attendance-report"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("AUTH-002"));
        verifyNoInteractions(attendanceReportService);
    }

    @Test
    @DisplayName("a caller who is not a party gets 404 RES-001 and learns nothing")
    void strangerGetsNotFound() throws Exception {
        when(attendanceReportService.report(eq(USER_ID), eq(501L)))
                .thenThrow(new ResourceNotFoundException("نوبت یافت نشد"));

        mockMvc.perform(get("/appointments/501/attendance-report").with(as(RoleName.PATIENT)))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("RES-001"));
    }

    @Test
    @DisplayName("an in-person appointment is 422 BIZ-010")
    void inPersonIsUnprocessable() throws Exception {
        when(attendanceReportService.report(eq(USER_ID), eq(501L)))
                .thenThrow(new BusinessRuleViolationException("این نوبت حضوری است"));

        mockMvc.perform(get("/appointments/501/attendance-report").with(as(RoleName.PATIENT)))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value("BIZ-010"));
    }

    @Test
    @DisplayName("the caller id comes from the token, never from the path")
    void callerIdComesFromTheToken() throws Exception {
        when(attendanceReportService.report(USER_ID, 501L)).thenReturn(incompleteReport());

        mockMvc.perform(get("/appointments/501/attendance-report").with(as(RoleName.DOCTOR)))
                .andExpect(status().isOk());

        org.mockito.Mockito.verify(attendanceReportService).report(USER_ID, 501L);
    }
}
