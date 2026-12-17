package ir.ArkByte.hamyar.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import ir.ArkByte.hamyar.assistant.api.AssistantController;
import ir.ArkByte.hamyar.assistant.api.dto.AssistantChatResponse;
import ir.ArkByte.hamyar.assistant.api.dto.AssistantChatResponse.Mode;
import ir.ArkByte.hamyar.assistant.api.dto.AssistantChatResponse.State;
import ir.ArkByte.hamyar.assistant.service.AssistantService;
import ir.ArkByte.hamyar.common.exception.BusinessRuleViolationException;
import ir.ArkByte.hamyar.common.exception.ForbiddenOperationException;
import ir.ArkByte.hamyar.common.exception.IntegrationUnavailableException;
import ir.ArkByte.hamyar.common.integration.SpeechToTextClient;
import ir.ArkByte.hamyar.common.integration.TextToSpeechClient;
import ir.ArkByte.hamyar.user.domain.RoleName;

/** HTTP contract of the voice assistant: chat, backend STT fallback and TTS. */
@WebMvcTest(AssistantController.class)
class AssistantControllerTest extends WebMvcTestSupport {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private AssistantService assistantService;

    @MockitoBean
    private TextToSpeechClient textToSpeechClient;

    @MockitoBean
    private SpeechToTextClient speechToTextClient;

    @Test
    @DisplayName("chat returns the assistant reply for a patient")
    void chatReturnsReply() throws Exception {
        AssistantChatResponse reply = new AssistantChatResponse(State.ASK,
                "لطفاً مشکل خود را بگویید.", "این راهنمایی تشخیص قطعی نیست.", null, List.of(),
                Mode.FALLBACK);
        when(assistantService.chat(eq(USER_ID), any())).thenReturn(reply);

        mockMvc.perform(post("/voice-assistant/chat")
                        .with(as(RoleName.PATIENT))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"history\":[{\"role\":\"user\",\"content\":\"سردرد دارم\"}]}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.state").value("ASK"))
                .andExpect(jsonPath("$.mode").value("FALLBACK"))
                .andExpect(jsonPath("$.message").value("لطفاً مشکل خود را بگویید."));

        verify(assistantService).chat(eq(USER_ID), any());
    }

    @Test
    @DisplayName("chat rejects an anonymous caller with 401 AUTH-002")
    void chatRequiresAuthentication() throws Exception {
        mockMvc.perform(post("/voice-assistant/chat")
                        .with(csrfToken())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"history\":[{\"role\":\"user\",\"content\":\"سردرد دارم\"}]}"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("AUTH-002"));

        verify(assistantService, never()).chat(any(), any());
    }

    @Test
    @DisplayName("chat rejects a non-patient role with 403")
    void chatRejectsNonPatient() throws Exception {
        mockMvc.perform(post("/voice-assistant/chat")
                        .with(as(RoleName.DOCTOR))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"history\":[{\"role\":\"user\",\"content\":\"سردرد دارم\"}]}"))
                .andExpect(status().isForbidden());

        verify(assistantService, never()).chat(any(), any());
    }

    @Test
    @DisplayName("chat without a CSRF token is 403 AUTH-011 before the service runs")
    void chatRequiresCsrf() throws Exception {
        when(accessTokenIssuer.verify(eq(TOKEN), any())).thenReturn(Optional.of(
                new ir.ArkByte.hamyar.auth.service.JwtAccessTokenIssuer.TokenClaims(USER_ID,
                        RoleName.PATIENT, NOW.plusSeconds(900))));

        mockMvc.perform(post("/voice-assistant/chat")
                        .header("Authorization", "Bearer " + TOKEN)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"history\":[{\"role\":\"user\",\"content\":\"سردرد دارم\"}]}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("AUTH-011"));

        verify(assistantService, never()).chat(any(), any());
    }

    @Test
    @DisplayName("transcribe returns the backend speech-to-text transcript")
    void transcribeReturnsTranscript() throws Exception {
        MockMultipartFile audio = new MockMultipartFile("audio", "voice.wav", "audio/wav",
                new byte[]{1, 2, 3});
        when(speechToTextClient.transcribe(any())).thenReturn("  از دیشب سردرد دارم  ");

        mockMvc.perform(multipart("/voice-assistant/transcribe")
                        .file(audio)
                        .with(as(RoleName.PATIENT)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.transcript").value("از دیشب سردرد دارم"));

        verify(speechToTextClient).transcribe(any());
    }

    @Test
    @DisplayName("transcribe rejects an empty transcript with 422 BIZ-010")
    void transcribeRejectsEmptyTranscript() throws Exception {
        MockMultipartFile audio = new MockMultipartFile("audio", "voice.wav", "audio/wav",
                new byte[]{1, 2, 3});
        when(speechToTextClient.transcribe(any())).thenReturn("   ");

        mockMvc.perform(multipart("/voice-assistant/transcribe")
                        .file(audio)
                        .with(as(RoleName.PATIENT)))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value("BIZ-010"));
    }

    @Test
    @DisplayName("transcribe maps an unavailable STT provider to 503 SRV-002")
    void transcribeMapsUnavailableProviderTo503() throws Exception {
        MockMultipartFile audio = new MockMultipartFile("audio", "voice.wav", "audio/wav",
                new byte[]{1, 2, 3});
        when(speechToTextClient.transcribe(any()))
                .thenThrow(new IntegrationUnavailableException(
                        "سرویس تبدیل گفتار به متن پیکربندی نشده است"));

        mockMvc.perform(multipart("/voice-assistant/transcribe")
                        .file(audio)
                        .with(as(RoleName.PATIENT)))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.code").value("SRV-002"));
    }

    @Test
    @DisplayName("transcribe rejects a non-patient role with 403")
    void transcribeRejectsNonPatient() throws Exception {
        MockMultipartFile audio = new MockMultipartFile("audio", "voice.wav", "audio/wav",
                new byte[]{1, 2, 3});
        when(speechToTextClient.transcribe(any()))
                .thenThrow(new ForbiddenOperationException("only patients"));

        mockMvc.perform(multipart("/voice-assistant/transcribe")
                        .file(audio)
                        .with(as(RoleName.DOCTOR)))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("transcribe requires authentication")
    void transcribeRequiresAuthentication() throws Exception {
        MockMultipartFile audio = new MockMultipartFile("audio", "voice.wav", "audio/wav",
                new byte[]{1, 2, 3});

        mockMvc.perform(multipart("/voice-assistant/transcribe").file(audio).with(csrfToken()))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("AUTH-002"));
    }

    @Test
    @DisplayName("speech returns audio/wav for the assistant reply")
    void speechReturnsWav() throws Exception {
        byte[] wav = new byte[]{'R', 'I', 'F', 'F', 0, 0, 0, 0};
        when(textToSpeechClient.synthesize("سلام")).thenReturn(wav);

        mockMvc.perform(post("/voice-assistant/speech")
                        .with(as(RoleName.PATIENT))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"text\":\"سلام\"}"))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith(MediaType.parseMediaType("audio/wav")))
                .andExpect(content().bytes(wav));
    }

    @Test
    @DisplayName("transcribe with blank text from the client fails as BIZ-010")
    void blankTranscriptFromServiceIsRejected() throws Exception {
        MockMultipartFile audio = new MockMultipartFile("audio", "voice.wav", "audio/wav",
                new byte[]{1, 2, 3});
        when(speechToTextClient.transcribe(any()))
                .thenThrow(new BusinessRuleViolationException("فایل صوتی خالی است"));

        mockMvc.perform(multipart("/voice-assistant/transcribe")
                        .file(audio)
                        .with(as(RoleName.PATIENT)))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value("BIZ-010"));
    }
}
