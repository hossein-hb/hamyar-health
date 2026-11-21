package ir.ArkByte.hamyar.common.integration;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import tools.jackson.databind.ObjectMapper;

/**
 * Thin client for the Groq OpenAI-compatible API: JSON chat completions (reminder text parsing)
 * and Whisper transcription (voice endpoints). Uses only {@code java.net.http}.
 *
 * <p>Without {@code GROQ_API_KEY} {@link #isConfigured()} is false and every caller falls back to
 * its rule-based implementation. Failures are reported as {@link IllegalStateException}; the
 * callers decide whether to fall back (parsers) or answer 503 (speech-to-text).</p>
 */
@Component
public class GroqClient {

    private static final String BASE = "https://api.groq.com/openai/v1";

    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();
    private final ObjectMapper mapper;
    private final String apiKey;
    private final String chatModel;
    private final String whisperModel;

    public GroqClient(ObjectMapper mapper,
                      @Value("${hamyar.llm.groq-api-key:}") String apiKey,
                      @Value("${hamyar.llm.groq-model:llama-3.3-70b-versatile}") String chatModel,
                      @Value("${hamyar.llm.whisper-model:whisper-large-v3}") String whisperModel) {
        this.mapper = mapper;
        this.apiKey = apiKey == null ? "" : apiKey.trim();
        this.chatModel = chatModel;
        this.whisperModel = whisperModel;
    }

    public boolean isConfigured() {
        return !apiKey.isEmpty();
    }

    /** Returns the model's text for one system + user message, asking for a JSON object. */
    public String chatJson(String system, String user) {
        Map<String, Object> body = Map.of(
                "model", chatModel,
                "temperature", 0,
                "max_tokens", 300,
                "response_format", Map.of("type", "json_object"),
                "messages", List.of(
                        Map.of("role", "system", "content", system),
                        Map.of("role", "user", "content", user)));
        HttpRequest request = HttpRequest.newBuilder(URI.create(BASE + "/chat/completions"))
                .timeout(Duration.ofSeconds(15))
                .header("Authorization", "Bearer " + apiKey)
                .header("Content-Type", "application/json")
                .header("User-Agent", "hamyar-backend/0.1")
                .POST(HttpRequest.BodyPublishers.ofString(mapper.writeValueAsString(body), StandardCharsets.UTF_8))
                .build();

        Map<?, ?> response = mapper.readValue(send(request), Map.class);
        Object choices = response.get("choices");
        if (choices instanceof List<?> list && !list.isEmpty() && list.get(0) instanceof Map<?, ?> first
                && first.get("message") instanceof Map<?, ?> message
                && message.get("content") instanceof String content) {
            return content;
        }
        throw new IllegalStateException("Groq: unexpected chat response shape");
    }

    /** Transcribes one recording with Whisper; the language is fixed to Persian. */
    public String transcribe(byte[] audio, String filename, String contentType) {
        String boundary = "----hamyar" + UUID.randomUUID();
        ByteArrayOutputStream out = new ByteArrayOutputStream(audio.length + 1024);
        field(out, boundary, "model", whisperModel);
        field(out, boundary, "language", "fa");
        field(out, boundary, "response_format", "json");
        field(out, boundary, "temperature", "0");
        String safeName = filename == null || filename.isBlank()
                ? "audio.webm" : filename.replaceAll("[\"\\r\\n\\\\]", "_");
        String type = contentType == null || contentType.isBlank() ? "application/octet-stream" : contentType;
        write(out, "--" + boundary + "\r\nContent-Disposition: form-data; name=\"file\"; filename=\""
                + safeName + "\"\r\nContent-Type: " + type + "\r\n\r\n");
        out.writeBytes(audio);
        write(out, "\r\n--" + boundary + "--\r\n");

        HttpRequest request = HttpRequest.newBuilder(URI.create(BASE + "/audio/transcriptions"))
                .timeout(Duration.ofSeconds(60))
                .header("Authorization", "Bearer " + apiKey)
                .header("Content-Type", "multipart/form-data; boundary=" + boundary)
                .header("User-Agent", "hamyar-backend/0.1")
                .POST(HttpRequest.BodyPublishers.ofByteArray(out.toByteArray()))
                .build();

        Map<?, ?> response = mapper.readValue(send(request), Map.class);
        return response.get("text") instanceof String text ? text.trim() : "";
    }

    private String send(HttpRequest request) {
        try {
            HttpResponse<String> response = http.send(request,
                    HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            if (response.statusCode() != 200) {
                String body = response.body();
                throw new IllegalStateException("Groq HTTP " + response.statusCode() + ": "
                        + body.substring(0, Math.min(300, body.length())));
            }
            return response.body();
        } catch (IOException e) {
            throw new IllegalStateException("Groq request failed: " + e.getMessage(), e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Groq request interrupted", e);
        }
    }

    private static void field(ByteArrayOutputStream out, String boundary, String name, String value) {
        write(out, "--" + boundary + "\r\nContent-Disposition: form-data; name=\"" + name + "\"\r\n\r\n"
                + value + "\r\n");
    }

    private static void write(ByteArrayOutputStream out, String text) {
        out.writeBytes(text.getBytes(StandardCharsets.UTF_8));
    }
}
