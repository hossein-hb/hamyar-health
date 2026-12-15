package ir.ArkByte.hamyar.common.integration;

import org.springframework.stereotype.Component;
import org.springframework.web.multipart.MultipartFile;

import ir.ArkByte.hamyar.common.exception.IntegrationUnavailableException;

/**
 * Speech-to-text adapter used when server-side transcription is disabled.
 * The browser Web Speech API is the primary input; {@link GeminiSpeechToTextClient} is the
 * backend fallback adapter.
 */
@Component
public class UnavailableSpeechToTextClient implements SpeechToTextClient {

    @Override
    public String transcribe(MultipartFile audio) {
        throw new IntegrationUnavailableException(
                "تشخیص گفتار در مرورگر انجام می‌شود؛ ارسال فایل صوتی به بک‌اند پشتیبانی نمی‌شود"
        );
    }
}
