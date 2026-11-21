package ir.ArkByte.hamyar.common.integration;

import java.io.IOException;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Primary;
import org.springframework.stereotype.Component;
import org.springframework.web.multipart.MultipartFile;

import ir.ArkByte.hamyar.common.exception.BusinessRuleViolationException;
import ir.ArkByte.hamyar.common.exception.IntegrationUnavailableException;

/**
 * Whisper (Groq) adapter of the {@link SpeechToTextClient} port (B2-13 / FR-04).
 *
 * <p>{@code @Primary} makes it win over {@link NotConfiguredSpeechToTextClient}. Without a key it
 * delegates to that placeholder, so the behaviour is unchanged (503 SRV-002). Note that the audio
 * leaves the server for Groq; mention this in the privacy notes (NFR-02/03).</p>
 */
@Primary
@Component
public class GroqSpeechToTextClient implements SpeechToTextClient {

    private static final Logger log = LoggerFactory.getLogger(GroqSpeechToTextClient.class);

    private final GroqClient groq;
    private final NotConfiguredSpeechToTextClient notConfigured;

    public GroqSpeechToTextClient(GroqClient groq, NotConfiguredSpeechToTextClient notConfigured) {
        this.groq = groq;
        this.notConfigured = notConfigured;
    }

    @Override
    public String transcribe(MultipartFile audio) {
        if (!groq.isConfigured()) {
            return notConfigured.transcribe(audio);
        }
        String transcript;
        try {
            transcript = groq.transcribe(audio.getBytes(), audio.getOriginalFilename(), audio.getContentType());
        } catch (IOException | RuntimeException e) {
            log.warn("Whisper transcription failed: {}", e.getMessage());
            throw new IntegrationUnavailableException(
                    "تبدیل گفتار به متن انجام نشد؛ دوباره تلاش کنید یا از ورودی متنی استفاده کنید");
        }
        if (transcript.isBlank()) {
            throw new BusinessRuleViolationException("صدایی تشخیص داده نشد؛ دوباره و واضح‌تر بگویید");
        }
        return transcript;
    }
}
