package ir.ArkByte.hamyar.assistant.api;

import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import ir.ArkByte.hamyar.assistant.api.dto.AssistantChatRequest;
import ir.ArkByte.hamyar.assistant.api.dto.AssistantChatResponse;
import ir.ArkByte.hamyar.assistant.api.dto.SpeechRequest;
import ir.ArkByte.hamyar.assistant.api.dto.TranscriptResponse;
import ir.ArkByte.hamyar.assistant.service.AssistantService;
import ir.ArkByte.hamyar.common.exception.BusinessRuleViolationException;
import ir.ArkByte.hamyar.common.exception.ForbiddenOperationException;
import ir.ArkByte.hamyar.common.integration.SpeechToTextClient;
import ir.ArkByte.hamyar.common.integration.TextToSpeechClient;
import ir.ArkByte.hamyar.common.web.HamyarPrincipal;
import ir.ArkByte.hamyar.user.domain.RoleName;
import jakarta.validation.Valid;

/**
 * Booking assistant:
 * Speech recognition runs in the browser (Web Speech API). A recorded clip can be uploaded to
 * {@code /transcribe} as the backend fallback. This controller also handles conversation and
 * text-to-speech. Booking itself remains in the existing appointment proposal endpoints.
 */
@RestController
@RequestMapping("/voice-assistant")
@Tag(
        name = "Voice assistant",
        description = "Booking conversation, backend speech-to-text fallback and text-to-speech."
)
public class AssistantController {

    private final AssistantService assistantService;
    private final TextToSpeechClient textToSpeechClient;
    private final SpeechToTextClient speechToTextClient;

    public AssistantController(
            AssistantService assistantService,
            TextToSpeechClient textToSpeechClient,
            SpeechToTextClient speechToTextClient) {
        this.assistantService = assistantService;
        this.textToSpeechClient = textToSpeechClient;
        this.speechToTextClient = speechToTextClient;
    }

    @Operation(
            summary = "One assistant step: follow-up question or real doctor/slot options"
    )
    @PostMapping("/chat")
    public AssistantChatResponse chat(
            @AuthenticationPrincipal HamyarPrincipal principal,
            @Valid @RequestBody AssistantChatRequest request) {

        requirePatient(principal);
        return assistantService.chat(principal.id(), request);
    }

    @Operation(summary = "Transcribe a recorded voice clip (backend speech-to-text fallback)")
    @PostMapping(value = "/transcribe", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public TranscriptResponse transcribe(
            @AuthenticationPrincipal HamyarPrincipal principal,
            @RequestPart("audio") MultipartFile audio) {

        requirePatient(principal);
        String transcript = speechToTextClient.transcribe(audio);
        if (transcript == null || transcript.isBlank()) {
            throw new BusinessRuleViolationException("متنی از فایل صوتی تشخیص داده نشد");
        }
        return new TranscriptResponse(transcript.trim());
    }

    @Operation(summary = "Speak a reply using text-to-speech (audio/wav)")
    @PostMapping("/speech")
    public ResponseEntity<byte[]> speech(
            @AuthenticationPrincipal HamyarPrincipal principal,
            @Valid @RequestBody SpeechRequest request) {

        requirePatient(principal);

        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType("audio/wav"))
                .cacheControl(CacheControl.noStore())
                .body(textToSpeechClient.synthesize(request.text()));
    }

    private static void requirePatient(HamyarPrincipal principal) {
        if (!principal.hasRole(RoleName.PATIENT)) {
            throw new ForbiddenOperationException(
                    "دستیار نوبت‌دهی فقط برای بیماران در دسترس است"
            );
        }
    }
}
