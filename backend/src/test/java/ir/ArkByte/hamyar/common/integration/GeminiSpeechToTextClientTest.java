package ir.ArkByte.hamyar.common.integration;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;

import ir.ArkByte.hamyar.common.exception.BusinessRuleViolationException;
import ir.ArkByte.hamyar.common.exception.IntegrationUnavailableException;
import tools.jackson.databind.json.JsonMapper;

/** Validation and response parsing of the Gemini speech-to-text fallback adapter. */
class GeminiSpeechToTextClientTest {

    private static final JsonMapper MAPPER = JsonMapper.builder().build();

    private static GeminiSpeechToTextClient client(String apiKey) {
        return new GeminiSpeechToTextClient(apiKey, "gemini-2.5-flash", MAPPER);
    }

    @Test
    @DisplayName("a blank API key reports the STT service as unavailable")
    void blankKeyIsUnavailable() {
        MockMultipartFile audio = new MockMultipartFile("audio", "voice.wav", "audio/wav",
                new byte[]{1, 2, 3});
        assertThrows(IntegrationUnavailableException.class, () -> client(" ").transcribe(audio));
    }

    @Test
    @DisplayName("an empty or non-audio upload is a business rule violation")
    void validatesUpload() {
        GeminiSpeechToTextClient stt = client("test-key");
        MockMultipartFile empty = new MockMultipartFile("audio", "voice.wav", "audio/wav", new byte[0]);
        MockMultipartFile text = new MockMultipartFile("audio", "voice.txt", "text/plain",
                new byte[]{1, 2, 3});

        assertThrows(BusinessRuleViolationException.class, () -> stt.transcribe(empty));
        assertThrows(BusinessRuleViolationException.class, () -> stt.transcribe(text));
    }

    @Test
    @DisplayName("parses and trims the transcript from a Gemini response")
    void parsesTranscript() throws Exception {
        String response = """
                {"candidates":[{"content":{"parts":[{"text":"  از دیشب سردرد دارم  "}]}}]}
                """;
        assertEquals("از دیشب سردرد دارم", client("test-key").parseTranscript(response));
    }

    @Test
    @DisplayName("returns null when the model produces only whitespace")
    void blankTranscriptReturnsNull() throws Exception {
        String response = """
                {"candidates":[{"content":{"parts":[{"text":"   "}]}}]}
                """;
        assertNull(client("test-key").parseTranscript(response));
    }

    @Test
    @DisplayName("a response without candidates is reported as unavailable")
    void missingCandidatesIsUnavailable() {
        assertThrows(IntegrationUnavailableException.class,
                () -> client("test-key").parseTranscript("{\"candidates\":[]}"));
    }
}
