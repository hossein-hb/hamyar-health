package ir.ArkByte.hamyar.common.integration;

import org.springframework.web.multipart.MultipartFile;

/**
 * Port for the speech-to-text provider behind the two voice endpoints (3.2.2 and 4.1.2).
 *
 * <p>No provider is part of the MVP stack (see the AI feasibility study), so the only
 * implementation is {@link NotConfiguredSpeechToTextClient}. A real adapter replaces that bean
 * without touching the services.</p>
 */
public interface SpeechToTextClient {

    /**
     * Transcribes one uploaded recording.
     *
     * @param audio the {@code multipart/form-data} file (webm, wav or mp3, at most 10 MiB)
     * @return the transcript
     */
    String transcribe(MultipartFile audio);
}
