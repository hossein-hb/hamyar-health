
package ir.ArkByte.hamyar.common.integration;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import ir.ArkByte.hamyar.common.exception.IntegrationUnavailableException;

import tools.jackson.databind.ObjectMapper;

@Component
public class GeminiClient {

    private static final String API_URL =
            "https://generativelanguage.googleapis.com/v1beta/models/";

    private final String apiKey;
    private final String model;
    private final ObjectMapper mapper;
    private final HttpClient httpClient;

    public GeminiClient(
            @Value("${hamyar.llm.gemini.api-key:}") String apiKey,
            @Value("${hamyar.llm.gemini.model:gemini-3.5-flash-lite}") String model,
            ObjectMapper mapper) {

        this.apiKey = apiKey;
        this.model = model;
        this.mapper = mapper;

        this.httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(15))
                .build();
    }

    public String chatJson(
            String systemInstruction,
            List<Map<String, String>> turns) {

        if (apiKey == null || apiKey.isBlank()) {
            throw new IntegrationUnavailableException(
                    "کلید API سرویس Gemini تنظیم نشده است");
        }

        try {
            Map<String, Object> body = new HashMap<>();

            body.put("systemInstruction", Map.of(
                    "parts", List.of(
                            Map.of("text", systemInstruction)
                    )
            ));

            List<Map<String, Object>> contents = new ArrayList<>();

            for (Map<String, String> turn : turns) {
                String role = "assistant".equalsIgnoreCase(turn.get("role"))
                        ? "model"
                        : "user";

                contents.add(Map.of(
                        "role", role,
                        "parts", List.of(
                                Map.of("text", turn.get("content"))
                        )
                ));
            }

            body.put("contents", contents);

            body.put("generationConfig", Map.of(
                    "temperature", 0,
                    "maxOutputTokens", 600,
                    "responseMimeType", "application/json"
            ));

            String requestBody = mapper.writeValueAsString(body);

            HttpRequest request = HttpRequest.newBuilder()
                    .uri(URI.create(
                            API_URL + model + ":generateContent"))
                    .timeout(Duration.ofSeconds(45))
                    .header("Content-Type", "application/json")
                    .header("x-goog-api-key", apiKey)
                    .POST(HttpRequest.BodyPublishers.ofString(requestBody))
                    .build();

            HttpResponse<String> response = httpClient.send(
                    request,
                    HttpResponse.BodyHandlers.ofString());

            if (response.statusCode() < 200
                    || response.statusCode() >= 300) {

                throw new IntegrationUnavailableException(
                        "ارتباط با سرویس Gemini ناموفق بود");
            }

            Map<?, ?> responseMap =
                    mapper.readValue(response.body(), Map.class);

            Object candidatesObject = responseMap.get("candidates");

            if (!(candidatesObject instanceof List<?> candidates)
                    || candidates.isEmpty()) {
                throw new IntegrationUnavailableException(
                        "سرویس Gemini پاسخ معتبری برنگرداند");
            }

            Object firstCandidate = candidates.get(0);

            if (!(firstCandidate instanceof Map<?, ?> candidate)) {
                throw new IntegrationUnavailableException(
                        "ساختار پاسخ Gemini نامعتبر است");
            }

            Object contentObject = candidate.get("content");

            if (!(contentObject instanceof Map<?, ?> content)) {
                throw new IntegrationUnavailableException(
                        "محتوای پاسخ Gemini موجود نیست");
            }

            Object partsObject = content.get("parts");

            if (!(partsObject instanceof List<?> parts)
                    || parts.isEmpty()) {
                throw new IntegrationUnavailableException(
                        "متن پاسخ Gemini موجود نیست");
            }

            Object firstPart = parts.get(0);

            if (!(firstPart instanceof Map<?, ?> part)
                    || !(part.get("text") instanceof String text)
                    || text.isBlank()) {
                throw new IntegrationUnavailableException(
                        "متن پاسخ Gemini معتبر نیست");
            }

            return text.trim();

        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IntegrationUnavailableException(
                    "درخواست Gemini متوقف شد");

        } catch (IOException e) {
            throw new IntegrationUnavailableException(
                    "ارتباط با سرویس Gemini برقرار نشد");
        }
    }
}
