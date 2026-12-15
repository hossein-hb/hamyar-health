package ir.ArkByte.hamyar.common.integration;

import org.springframework.web.multipart.MultipartFile;

/**
 * Port for the speech-to-text provider behind the two voice endpoints (3.2.2 and 4.1.2).
 *
 * <p>The voice assistant performs speech recognition in the browser first. The backend fallback
 * is {@link GeminiSpeechToTextClient}; when Gemini is not configured it answers 503 SRV-002.
 * {@link UnavailableSpeechToTextClient} is the adapter for deployments that disable server-side
 * transcription.</p>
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
