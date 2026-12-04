
package ir.ArkByte.hamyar.common.integration;

import org.springframework.context.annotation.Primary;
import org.springframework.stereotype.Component;
import org.springframework.web.multipart.MultipartFile;

import ir.ArkByte.hamyar.common.exception.IntegrationUnavailableException;

/**
 * Speech recognition is handled by the browser.
 * Legacy backend audio-upload endpoints remain available at the API level,
 * but server-side transcription is intentionally disabled.
 */
@Component
@Primary
public class UnavailableSpeechToTextClient implements SpeechToTextClient {

    @Override
    public String transcribe(MultipartFile audio) {
        throw new IntegrationUnavailableException(
                "تشخیص گفتار باید در مرورگر انجام شود؛ ارسال فایل صوتی به بک‌اند پشتیبانی نمی‌شود"
        );
    }
}
