package ir.ArkByte.hamyar.common.integration;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.Base64;
import java.util.List;
import java.util.Map;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Primary;
import org.springframework.stereotype.Component;
import org.springframework.web.multipart.MultipartFile;

import ir.ArkByte.hamyar.common.exception.BusinessRuleViolationException;
import ir.ArkByte.hamyar.common.exception.IntegrationUnavailableException;
import tools.jackson.databind.ObjectMapper;

/**
 * Gemini speech-to-text adapter for the backend fallback path.
 *
 * <p>The browser Web Speech API is the primary speech input. When the browser cannot
 * recognize speech, the recorded clip is uploaded and transcribed here. The API key stays on
 * the backend and is sent in the {@code x-goog-api-key} header.</p>
 */
@Component
@Primary
public class GeminiSpeechToTextClient implements SpeechToTextClient {

    private static final String API_URL =
            "https://generativelanguage.googleapis.com/v1beta/models/";
    private static final long MAX_AUDIO_BYTES = 10L * 1024 * 1024;
    private static final String TRANSCRIBE_PROMPT =
            "Transcribe this Persian audio message verbatim. Return only the transcribed text, "
                    + "with no extra words, punctuation changes, or explanations.";

    private final String apiKey;
    private final String model;
    private final ObjectMapper mapper;
    private final HttpClient httpClient;

    public GeminiSpeechToTextClient(
            @Value("${hamyar.stt.gemini.api-key:}") String apiKey,
            @Value("${hamyar.stt.gemini.model:gemini-3.5-flash-lite}") String model,
            ObjectMapper mapper) {
        this.apiKey = apiKey;
        this.model = model;
        this.mapper = mapper;
        this.httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(15))
                .build();
    }

    @Override
    public String transcribe(MultipartFile audio) {
        if (apiKey == null || apiKey.isBlank()) {
            throw new IntegrationUnavailableException(
                    "سرویس تبدیل گفتار به متن پیکربندی نشده است");
        }
        if (audio == null || audio.isEmpty()) {
            throw new BusinessRuleViolationException("فایل صوتی خالی است");
        }
        if (audio.getSize() > MAX_AUDIO_BYTES) {
            throw new BusinessRuleViolationException("حجم فایل صوتی بیش از حد مجاز است");
        }
        String mimeType = normalizeMimeType(audio.getContentType());
        if (mimeType == null) {
            throw new BusinessRuleViolationException("نوع فایل صوتی پشتیبانی نمی‌شود");
        }

        try {
            String base64Audio = Base64.getEncoder().encodeToString(audio.getBytes());

            Map<String, Object> body = Map.of(
                    "contents", List.of(
                            Map.of("parts", List.of(
                                    Map.of("text", TRANSCRIBE_PROMPT),
                                    Map.of("inlineData", Map.of(
                                            "mimeType", mimeType,
                                            "data", base64Audio))
                            ))
                    ),
                    "generationConfig", Map.of(
                            "temperature", 0,
                            "maxOutputTokens", 1024));

            String requestBody = mapper.writeValueAsString(body);

            HttpRequest request = HttpRequest.newBuilder()
                    .uri(URI.create(API_URL + model + ":generateContent"))
                    .timeout(Duration.ofSeconds(90))
                    .header("Content-Type", "application/json")
                    .header("x-goog-api-key", apiKey)
                    .POST(HttpRequest.BodyPublishers.ofString(requestBody))
                    .build();

            HttpResponse<String> response = httpClient.send(request,
                    HttpResponse.BodyHandlers.ofString());

            if (response.statusCode() < 200 || response.statusCode() >= 300) {
                throw new IntegrationUnavailableException(
                        "Gemini STT request failed with status: " + response.statusCode());
            }

            return parseTranscript(response.body());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IntegrationUnavailableException("Gemini STT request was interrupted");
        } catch (IOException | IllegalArgumentException e) {
            throw new IntegrationUnavailableException("Could not process Gemini STT response");
        }
    }

    /** The base MIME type sent to Gemini; {@code null} when the upload is not audio. */
    private static String normalizeMimeType(String contentType) {
        if (contentType == null) {
            return null;
        }
        String base = contentType.split(";", 2)[0].trim().toLowerCase();
        if (base.equals("audio/wav") || base.equals("audio/x-wav") || base.equals("audio/wave")) {
            return "audio/wav";
        }
        return base.startsWith("audio/") ? base : null;
    }

    /** Extracts the transcript text from a Gemini {@code generateContent} response. */
    String parseTranscript(String responseBody) throws IOException {
        Map<String, ?> responseMap = mapper.readValue(responseBody, Map.class);

        Object candidatesObject = responseMap.get("candidates");
        if (!(candidatesObject instanceof List<?> candidates) || candidates.isEmpty()) {
            throw new IntegrationUnavailableException("Gemini STT returned no candidates");
        }
        Object firstCandidate = candidates.get(0);
        if (!(firstCandidate instanceof Map<?, ?> candidate)) {
            throw new IntegrationUnavailableException("Invalid Gemini STT response structure");
        }
        Object contentObject = candidate.get("content");
        if (!(contentObject instanceof Map<?, ?> content)) {
            throw new IntegrationUnavailableException("Gemini STT response has no content");
        }
        Object partsObject = content.get("parts");
        if (!(partsObject instanceof List<?> parts) || parts.isEmpty()) {
            throw new IntegrationUnavailableException("Gemini STT response has no parts");
        }
        Object firstPart = parts.get(0);
        if (!(firstPart instanceof Map<?, ?> part)) {
            throw new IntegrationUnavailableException("Gemini STT response has no valid part");
        }
        Object textObject = part.get("text");
        if (!(textObject instanceof String transcript)) {
            throw new IntegrationUnavailableException("Gemini STT response has no text");
        }
        String trimmed = transcript.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
