package ir.ArkByte.hamyar.assistant.api.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Body of POST /voice-assistant/speech. */
public record SpeechRequest(@NotBlank @Size(max = 800) String text) {
}
