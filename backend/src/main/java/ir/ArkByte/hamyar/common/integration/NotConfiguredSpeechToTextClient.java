package ir.ArkByte.hamyar.common.integration;

import org.springframework.stereotype.Component;
import org.springframework.web.multipart.MultipartFile;

import ir.ArkByte.hamyar.common.exception.IntegrationUnavailableException;

/**
 * Placeholder speech-to-text adapter.
 *
 * <p>TODO: integrate the chosen provider (Whisper-compatible endpoint) and keep the same port. The
 * MVP has no provider configured, so the voice variants of the reminder request and of the AI
 * assessment cannot produce a transcript; they fail with 503 SRV-002 instead of pretending to
 * understand the audio. Text requests and every other endpoint keep working through the rule-based
 * fallback.</p>
 */
@Component
public class NotConfiguredSpeechToTextClient implements SpeechToTextClient {

    @Override
    public String transcribe(MultipartFile audio) {
        throw new IntegrationUnavailableException(
                "سرویس تبدیل گفتار به متن در این نسخه پیکربندی نشده است؛ از ورودی متنی استفاده کنید");
    }
}
