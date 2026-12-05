package ir.ArkByte.hamyar.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import ir.ArkByte.hamyar.assessment.api.AssessmentController;
import ir.ArkByte.hamyar.assessment.api.dto.AssessmentResponse;
import ir.ArkByte.hamyar.assessment.api.dto.NextStepSuggestion;
import ir.ArkByte.hamyar.assessment.service.AssessmentService;
import ir.ArkByte.hamyar.common.exception.ConflictException;
import ir.ArkByte.hamyar.common.exception.IntegrationUnavailableException;
import ir.ArkByte.hamyar.user.domain.RoleName;

/** HTTP contract of the assessment endpoints (4.1.1-4.1.7), including the stubbed voice path. */
@WebMvcTest(AssessmentController.class)
class AssessmentControllerTest extends WebMvcTestSupport {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private AssessmentService assessmentService;

    @Test
    @DisplayName("4.1.1 a text assessment returns 201")
    void createReturnsCreated() throws Exception {
        AssessmentResponse response = new AssessmentResponse(77L, "درد قفسه سینه دارم", null,
                false, null, "این نتیجه جایگزین معاینه پزشک نیست.",
                NextStepSuggestion.BOOK_APPOINTMENT, null,
                Instant.parse("2026-12-03T20:00:00Z"));
        when(assessmentService.create(eq(USER_ID), any())).thenReturn(response);

        mockMvc.perform(post("/assessments").with(as(RoleName.PATIENT)).with(csrfToken())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"text\":\"درد قفسه سینه دارم\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(77))
                .andExpect(jsonPath("$.text").value("درد قفسه سینه دارم"))
                .andExpect(jsonPath("$.nextStepSuggestion").value("BOOK_APPOINTMENT"));

        verify(assessmentService).create(eq(USER_ID), any());
    }

    @Test
    @DisplayName("4.1.1 an empty text is 422 VAL-010")
    void emptyTextIsRejected() throws Exception {
        mockMvc.perform(post("/assessments").with(as(RoleName.PATIENT)).with(csrfToken())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"text\":\"\"}"))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value("VAL-010"));
    }

    @Test
    @DisplayName("4.1.2 the audio endpoint reports the stub as 503 SRV-002")
    void voiceEndpointReportsTheStub() throws Exception {
        MockMultipartFile audio = new MockMultipartFile("audio", "voice.webm", "audio/webm",
                new byte[]{1, 2, 3});
        when(assessmentService.createFromAudio(eq(USER_ID), any()))
                .thenThrow(new IntegrationUnavailableException(
                        "سرویس تبدیل گفتار به متن پیکربندی نشده است"));

        mockMvc.perform(multipart("/assessments/voice").file(audio).with(as(RoleName.PATIENT))
                                .with(csrfToken()))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.code").value("SRV-002"));
    }

    @Test
    @DisplayName("4.1.6 a repeated feedback maps to 409 BIZ-004")
    void duplicateFeedbackConflicts() throws Exception {
        when(assessmentService.feedback(eq(USER_ID), eq(77L), any()))
                .thenThrow(ConflictException.invalidState("قبلاً بازخورد ثبت شده است"));

        mockMvc.perform(post("/assessments/77/feedback").with(as(RoleName.PATIENT)).with(csrfToken())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"rating\":4}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("BIZ-004"));
    }

    @Test
    @DisplayName("4.1.3 an anonymous history request is 401")
    void historyRequiresAuthentication() throws Exception {
        mockMvc.perform(get("/assessments"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("AUTH-002"));
    }
}
