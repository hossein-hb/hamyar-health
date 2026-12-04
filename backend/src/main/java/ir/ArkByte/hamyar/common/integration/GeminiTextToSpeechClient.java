package ir.ArkByte.hamyar.common.integration;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.time.Duration;
import java.util.Base64;
import java.util.List;
import java.util.Map;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import ir.ArkByte.hamyar.common.exception.IntegrationUnavailableException;
import tools.jackson.databind.ObjectMapper;

@Component
public class GeminiTextToSpeechClient implements TextToSpeechClient {

    private static final String API_URL =
            "https://generativelanguage.googleapis.com/v1beta/models/";

    private static final int SAMPLE_RATE = 24000;
    private static final int CHANNELS = 1;
    private static final int BITS_PER_SAMPLE = 16;

    private final String apiKey;
    private final String model;
    private final String voice;
    private final ObjectMapper mapper;
    private final HttpClient httpClient;

    public GeminiTextToSpeechClient(
            @Value("${hamyar.tts.gemini.api-key:}") String apiKey,
            @Value("${hamyar.tts.gemini.model:gemini-2.5-flash-preview-tts}") String model,
            @Value("${hamyar.tts.gemini.voice:Kore}") String voice,
            ObjectMapper mapper) {

        this.apiKey = apiKey;
        this.model = model;
        this.voice = voice;
        this.mapper = mapper;

        this.httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(15))
                .build();
    }

    @Override
    public byte[] synthesize(String text) {

        if (apiKey == null || apiKey.isBlank()) {
            throw new IntegrationUnavailableException(
                    "Gemini API key is not configured");
        }

        if (text == null || text.isBlank()) {
            throw new IntegrationUnavailableException(
                    "Text for speech synthesis is empty");
        }

        try {
            Map<String, Object> body = Map.of(
                    "contents", List.of(
                            Map.of(
                                    "parts", List.of(
                                            Map.of("text", text)
                                    )
                            )
                    ),
                    "generationConfig", Map.of(
                            "responseModalities", List.of("AUDIO"),
                            "speechConfig", Map.of(
                                    "voiceConfig", Map.of(
                                            "prebuiltVoiceConfig", Map.of(
                                                    "voiceName", voice
                                            )
                                    )
                            )
                    )
            );

            String requestBody = mapper.writeValueAsString(body);

            HttpRequest request = HttpRequest.newBuilder()
                    .uri(URI.create(
                            API_URL + model + ":generateContent"))
                    .timeout(Duration.ofSeconds(90))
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
                        "Gemini TTS request failed");
            }

            Map<?, ?> responseMap =
                    mapper.readValue(response.body(), Map.class);

            Object candidatesObject = responseMap.get("candidates");

            if (!(candidatesObject instanceof List<?> candidates)
                    || candidates.isEmpty()) {
                throw new IntegrationUnavailableException(
                        "Gemini TTS returned no candidates");
            }

            Object candidateObject = candidates.get(0);

            if (!(candidateObject instanceof Map<?, ?> candidate)) {
                throw new IntegrationUnavailableException(
                        "Invalid Gemini TTS response");
            }

            Object contentObject = candidate.get("content");

            if (!(contentObject instanceof Map<?, ?> content)) {
                throw new IntegrationUnavailableException(
                        "Gemini TTS response has no content");
            }

            Object partsObject = content.get("parts");

            if (!(partsObject instanceof List<?> parts)) {
                throw new IntegrationUnavailableException(
                        "Gemini TTS response has no audio parts");
            }

            for (Object partObject : parts) {

                if (!(partObject instanceof Map<?, ?> part)) {
                    continue;
                }

                Object inlineDataObject = part.get("inlineData");

                if (!(inlineDataObject instanceof Map<?, ?> inlineData)) {
                    continue;
                }

                Object dataObject = inlineData.get("data");
                Object mimeTypeObject = inlineData.get("mimeType");

                if (!(dataObject instanceof String encodedAudio)
                        || encodedAudio.isBlank()) {
                    continue;
                }

                String mimeType = mimeTypeObject instanceof String value
                        ? value.toLowerCase()
                        : "";

                byte[] audioBytes = Base64.getDecoder()
                        .decode(encodedAudio);

                if (mimeType.contains("wav")) {
                    return audioBytes;
                }

                if (mimeType.contains("pcm")
                        || mimeType.contains("l16")) {
                    return toWav(audioBytes);
                }

                throw new IntegrationUnavailableException(
                        "Unsupported Gemini audio format: " + mimeType);
            }

            throw new IntegrationUnavailableException(
                    "Gemini TTS returned no audio data");

        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();

            throw new IntegrationUnavailableException(
                    "Gemini TTS request was interrupted");

        } catch (IOException | IllegalArgumentException e) {
            throw new IntegrationUnavailableException(
                    "Could not process Gemini TTS response");
        }
    }

    private byte[] toWav(byte[] pcmData) throws IOException {

        int byteRate = SAMPLE_RATE * CHANNELS * BITS_PER_SAMPLE / 8;
        int blockAlign = CHANNELS * BITS_PER_SAMPLE / 8;

        ByteArrayOutputStream output = new ByteArrayOutputStream();

        output.write("RIFF".getBytes(java.nio.charset.StandardCharsets.US_ASCII));
        writeIntLE(output, 36 + pcmData.length);
        output.write("WAVE".getBytes(java.nio.charset.StandardCharsets.US_ASCII));

        output.write("fmt ".getBytes(java.nio.charset.StandardCharsets.US_ASCII));
        writeIntLE(output, 16);
        writeShortLE(output, 1);
        writeShortLE(output, CHANNELS);
        writeIntLE(output, SAMPLE_RATE);
        writeIntLE(output, byteRate);
        writeShortLE(output, blockAlign);
        writeShortLE(output, BITS_PER_SAMPLE);

        output.write("data".getBytes(java.nio.charset.StandardCharsets.US_ASCII));
        writeIntLE(output, pcmData.length);
        output.write(pcmData);

        return output.toByteArray();
    }

    private void writeIntLE(ByteArrayOutputStream output, int value) {
        output.writeBytes(
                ByteBuffer.allocate(4)
                        .order(ByteOrder.LITTLE_ENDIAN)
                        .putInt(value)
                        .array()
        );
    }

    private void writeShortLE(ByteArrayOutputStream output, int value) {
        output.writeBytes(
                ByteBuffer.allocate(2)
                        .order(ByteOrder.LITTLE_ENDIAN)
                        .putShort((short) value)
                        .array()
        );
    }
}